package gr.skam.tutor.engine;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.ortools.Loader;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import com.google.ortools.sat.LinearExpr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds timetables with the OR-Tools CP-SAT solver, one weight at a time.
 *
 * <p>The weights are strictly ordered: placement, then alone or in a group, then the teacher's
 * wishes, then preferred times (the last year of upper high school counted more), then the
 * teacher's travel. The wishes come before the students' times because the choices of a student
 * are usually on different days: after them, a wish about days could hardly ever be kept
 * (measured on nine weeks: 34 lessons against a wish, instead of 16).
 *
 * <p>The solver runs once per weight: it minimizes the cost of that weight, then the best value
 * found is fixed as a rule ("no worse than this") before the next weight is minimized. A lower
 * weight can therefore never be bought with a higher one, with no need for huge multipliers that
 * slow the solver. Each run starts from the previous answer (a hint), so it only has to improve
 * on it.
 *
 * <p>Deterministic first: the solver stops on its own count of work ("deterministic time"),
 * not on the clock. Several workers search in parallel in interleaved mode, which runs them in
 * fixed batches so that their order of finishing cannot change the answer, and the work limit
 * is checked between batches; so the reported work can exceed the limit (about three times
 * with four workers), always by the same amount for the same problem. The same problem gives
 * the same timetable as long as four things hold: the same OR-Tools version, the same
 * platform (its native library; Windows and Linux builds may differ), the same worker count,
 * and the clock safety net not reached. The number of cores and the load change only the
 * waiting time. The safety net is set well above what a normal machine needs; when it is
 * reached anyway, a warning is logged, because that answer may differ from run to run.
 *
 * <p>An alternative is solved the same way on a new model with two more rules (no lesson
 * fewer: {@link NoFewerLessons}; enough lessons moved: {@link DifferentLessons}), with a
 * single worker, starting from the best timetable as a hint: from there the
 * solver only has to move a few lessons, instead of building the week again. On a 40-student
 * week the hint halves the time of an alternative. One worker: with such a partial hint,
 * several workers crashed OR-Tools 9.15.
 *
 * <p>The size of the model is limited before it is built, because a form anyone can fill in
 * decides it: over the limit, lessons start on the hour only, and if they are still too many
 * there is no build ({@link LessonOptions}).
 *
 * <p>With very many options the work may run out before the solver finds any timetable. Only
 * then does it start again from one made without it ({@link SimpleTimetable}): measured, that
 * start finds and proves the best placement of thirty students free at any time, but gives
 * worse timetables than no start on ordinary weeks.
 *
 * <p>Stateless and safe to share between threads; every call builds its own model.
 */
public final class CpSatScheduler implements Scheduler {

    private static final Logger LOG = LoggerFactory.getLogger(CpSatScheduler.class);

    // Per weight: four, or five with wishes. Measured on a 40-student week, four
    // workers prove every weight (two do not, eight are slower on few cores).
    private static final double DEFAULT_WORK_PER_WEIGHT = 3.0;
    // With one worker (see ALTERNATIVE_WORKERS), the work that finds an alternative of a
    // 40-student week: about 21 s each, the best and two alternatives about 75 s (decision Π).
    private static final double DEFAULT_ALTERNATIVE_WORK_PER_WEIGHT = 3.0;
    private static final double DEFAULT_SECONDS_PER_WEIGHT = 30.0;
    private static final int SOLVER_WORKERS = 4;
    // One worker for alternatives: their hint (EarlierTimetableHint) is partial, without the
    // routes, and breaks the rule of moved lessons on purpose; with such a hint, interleaved
    // search with several workers crashed OR-Tools 9.15 (native check "heuristics.fixed_search !=
    // nullptr", which takes the JVM down; reported upstream, unresolved; reproduced by
    // AlternativeTest). The hints of schedule() are whole, valid answers, of the weight before or
    // of the simple timetable, and have not crashed. Starting from the hint, one worker is
    // enough.
    private static final int ALTERNATIVE_WORKERS = 1;

    // Yes/no variables. Measured: 98,000 trips took 1.9 GB and gave a timetable; at 134,000,
    // before the start from a simple timetable, the solver found none, and 235,000 took over 3 GB.
    private static final long DEFAULT_MODEL_LIMIT = 100_000;

    private final double workPerWeight;
    private final double alternativeWorkPerWeight;
    private final double secondsPerWeight;
    private final int workers;
    private final long modelLimit;

    /** Creates the scheduler with the production limits. */
    public CpSatScheduler() {
        this(DEFAULT_WORK_PER_WEIGHT, DEFAULT_ALTERNATIVE_WORK_PER_WEIGHT,
                DEFAULT_SECONDS_PER_WEIGHT, SOLVER_WORKERS, DEFAULT_MODEL_LIMIT);
    }

    // Visible for testing: small limits, or one worker, reach the paths of a solver that runs
    // out of work before it proves the best timetable, and of a week with too many options.
    CpSatScheduler(double workPerWeight, double alternativeWorkPerWeight,
            double secondsPerWeight, int workers, long modelLimit) {
        this.workPerWeight = workPerWeight;
        this.alternativeWorkPerWeight = alternativeWorkPerWeight;
        this.secondsPerWeight = secondsPerWeight;
        this.workers = workers;
        this.modelLimit = modelLimit;
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalStateException if the solver calls the model invalid or without any
     *         timetable, though placing nothing always is one (the school's hours, checked by
     *         {@link School}, never overlap, so the route can always visit them in turn), or
     *         the simple timetable breaks a rule of the model: a bug, not the data
     */
    @Override
    public Schedule schedule(ScheduleProblem problem) {
        Loader.loadNativeLibraries();
        Model built = model(problem, List.of());
        return solve(built, workPerWeight, workers, false)
                .or(() -> solveFromSimple(built, problem))
                .orElseThrow(() -> new NoScheduleFoundException(CpSolverStatus.UNKNOWN.name()));
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalStateException if the solver calls the model invalid: a bug in the model
     */
    @Override
    public Optional<Schedule> alternative(ScheduleProblem problem, List<Schedule> earlier) {
        if (earlier.isEmpty()) {
            throw new IllegalArgumentException("An alternative needs an earlier timetable");
        }
        Loader.loadNativeLibraries();
        Model built = model(problem, earlier);
        if (!DifferentLessons.addTo(built.cp(), built.timetable(), earlier)) {
            return Optional.empty();
        }
        EarlierTimetableHint.addTo(built.cp(), built.timetable(), earlier.getFirst());
        NoFewerLessons.addTo(built.cp(), built.timetable(), earlier.getFirst());
        return solve(built, alternativeWorkPerWeight, ALTERNATIVE_WORKERS, true);
    }

    /** Starts again from a simple timetable, after the solver found none by itself. */
    private Optional<Schedule> solveFromSimple(Model built, ScheduleProblem problem) {
        LOG.info("No timetable of {} students found; starting again from a simple one",
                problem.learners().size());
        if (!hintSimple(built, problem)) {
            return Optional.empty();
        }
        return solve(built, workPerWeight, workers, false);
    }

    /**
     * Suggests the simple timetable to the model. A small solve of a copy, with its lessons
     * fixed, fills in the teacher's routes, so that the hint is a whole and valid answer: a
     * partial one has crashed OR-Tools with several workers.
     *
     * @return whether there was work left to do it
     * @throws IllegalStateException if the simple timetable breaks a rule of the model: a bug
     */
    private boolean hintSimple(Model built, ScheduleProblem problem) {
        Map<TimetableModel.Option, Set<Long>> simple = SimpleTimetable.of(problem,
                built.timetable(), built.locks().kept());
        CpModel copy = built.cp().getClone();
        copy.clearObjective();
        for (TimetableModel.Option option : built.timetable().options()) {
            Set<Long> students = simple.getOrDefault(option, Set.of());
            copy.addEquality(option.happens(), students.isEmpty() ? 0 : 1);
            option.seats().forEach((id, seat) -> copy.addEquality(seat,
                    students.contains(id) ? 1 : 0));
        }
        CpSolver solver = newSolver(workPerWeight, 1);
        CpSolverStatus status = solver.solve(copy);
        if (status == CpSolverStatus.UNKNOWN) {
            LOG.warn("No routes for the simple timetable after {} s ({} units of work)",
                    solver.wallTime(), solver.response().getDeterministicTime());
            return false;
        }
        if (status != CpSolverStatus.OPTIMAL && status != CpSolverStatus.FEASIBLE) {
            throw new IllegalStateException("Simple timetable broken; solver status " + status);
        }
        built.hintFrom(solver);
        return true;
    }

    /** The model of the problem, small enough to build. */
    private Model model(ScheduleProblem problem, List<Schedule> earlier) {
        LessonOptions options = LessonOptions.within(problem, earlier, modelLimit);
        if (!options.complete()) {
            LOG.info("Too many options of {} students for {} variables: lessons start on the "
                    + "hour only", problem.learners().size(), modelLimit);
        }
        return Model.of(problem, options);
    }

    /**
     * Minimizes the weights one after another.
     *
     * @param mayHaveNone whether the added rules may leave no timetable at all
     * @return empty if the first weight ended without any timetable: out of work, or (only if
     *         {@code mayHaveNone}) none exists. Infeasible at a later weight is a bug: the
     *         answer of the weight before still satisfies every rule
     */
    private Optional<Schedule> solve(Model built, double work, int solverWorkers,
            boolean mayHaveNone) {
        List<LinearExpr> weights = built.costs().levels();
        Optional<Schedule> best = Optional.empty();
        // Proven only among the lessons it was given: with some left out, there may be a better
        // one.
        boolean provenBest = built.complete();
        for (LinearExpr cost : weights) {
            built.cp().clearObjective();
            built.cp().minimize(cost);
            CpSolver solver = newSolver(work, solverWorkers);
            CpSolverStatus status = solver.solve(built.cp());
            warnIfClockStopped(solver, status, weights.indexOf(cost) + 1);
            if (status == CpSolverStatus.UNKNOWN) {
                // Out of time before any answer at this weight: keep the weights above it.
                return best.map(found -> withProvenBest(found, false));
            }
            if (status == CpSolverStatus.INFEASIBLE && mayHaveNone && best.isEmpty()) {
                // Only before any answer: later weights keep the previous answer feasible.
                return Optional.empty();
            }
            if (status != CpSolverStatus.OPTIMAL && status != CpSolverStatus.FEASIBLE) {
                throw new IllegalStateException("Timetable model broken; solver status "
                        + status);
            }
            provenBest &= status == CpSolverStatus.OPTIMAL;
            built.cp().addLessOrEqual(cost, solver.value(cost));
            built.hintFrom(solver);
            best = Optional.of(TimetableReader.read(built.timetable(), solver,
                    built.costs().scoreFrom(solver), provenBest, built.locks()));
        }
        return best;
    }

    /** Logs when the clock, not the work limit, stopped the solver: the answer may vary. */
    private void warnIfClockStopped(CpSolver solver, CpSolverStatus status, int weight) {
        if (status != CpSolverStatus.OPTIMAL && solver.wallTime() >= secondsPerWeight) {
            LOG.warn("Clock safety net reached after {} s ({} units of work, status {}) on the "
                    + "weight {}; this timetable may differ from run to run",
                    solver.wallTime(), solver.response().getDeterministicTime(), status, weight);
        }
    }

    private CpSolver newSolver(double work, int solverWorkers) {
        return SolverSettings.newSolver(work, solverWorkers, secondsPerWeight);
    }

    private static Schedule withProvenBest(Schedule schedule, boolean provenBest) {
        return new Schedule(schedule.lessons(), schedule.unplaced(), schedule.score(),
                provenBest, schedule.setAsideLocks());
    }

    /** The model of one call: its rules, timetable, routes, costs and checked locks. */
    private record Model(CpModel cp, TimetableModel timetable, TravelRoutes routes,
            BrokenWishes wishes, TimetableCosts costs, LockedLessons.Outcome locks,
            boolean complete) {

        static Model of(ScheduleProblem problem, LessonOptions options) {
            CpModel cp = new CpModel();
            TimetableModel timetable = new TimetableModel(problem, options.candidates(), cp);
            LockedLessons.Outcome locks = LockedLessons.addTo(cp, timetable, problem);
            ForbiddenTimes.addTo(cp, timetable, problem.adjustments().forbidden());
            TravelRoutes routes = TravelRoutes.of(cp, timetable, problem);
            BrokenWishes wishes = new BrokenWishes(cp, timetable, problem.wishes());
            return new Model(cp, timetable, routes, wishes, new TimetableCosts(timetable, routes,
                    wishes, !problem.wishes().isEmpty()), locks, options.complete());
        }

        /** Suggests the solver's whole answer as the starting point of the next solve. */
        void hintFrom(CpSolver solver) {
            timetable.hintFrom(solver);
            routes.hintFrom(solver);
            wishes.hintFrom(solver);
        }
    }
}
