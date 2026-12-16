package gr.skam.tutor.engine;

import java.util.Optional;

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
 * <p>The weights are strictly ordered: placement, then alone or in a group, then preferred
 * times (the last year of upper high school counted more), then the teacher's travel. The
 * solver runs once per weight: it minimizes the cost of that weight, then the best value found
 * is fixed as a rule ("no worse than this") before the next weight is minimized. A lower weight
 * can therefore never be bought with a higher one, with no need for huge multipliers that slow
 * the solver. Each run starts from the previous answer (a hint), so it only has to improve on
 * it.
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
 * <p>Stateless and safe to share between threads; every call builds its own model.
 */
public final class CpSatScheduler implements Scheduler {

    private static final Logger LOG = LoggerFactory.getLogger(CpSatScheduler.class);

    // Per weight, four weights; measured on a 40-student week, four workers prove every weight
    // (two do not, eight are slower on few cores).
    private static final double DEFAULT_WORK_PER_WEIGHT = 3.0;
    private static final double DEFAULT_SECONDS_PER_WEIGHT = 30.0;
    private static final int SOLVER_WORKERS = 4;
    private static final int RANDOM_SEED = 42;
    private static final int NO_PROBING_IN_PRESOLVE = 0;

    private final double workPerWeight;
    private final double secondsPerWeight;
    private final int workers;

    /** Creates the scheduler with the production limits. */
    public CpSatScheduler() {
        this(DEFAULT_WORK_PER_WEIGHT, DEFAULT_SECONDS_PER_WEIGHT, SOLVER_WORKERS);
    }

    // Visible for testing: small limits, or one worker, reach the paths of a solver that runs
    // out of work before it proves the best timetable.
    CpSatScheduler(double workPerWeight, double secondsPerWeight, int workers) {
        this.workPerWeight = workPerWeight;
        this.secondsPerWeight = secondsPerWeight;
        this.workers = workers;
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalStateException if the solver calls the model invalid or without any
     *         timetable, though placing nothing always is one (the school's hours, checked by
     *         {@link School}, never overlap, so the route can always visit them in turn): a bug
     *         in the model, not the data
     */
    @Override
    public Schedule schedule(ScheduleProblem problem) {
        Loader.loadNativeLibraries();
        CpModel model = new CpModel();
        TimetableModel timetable = new TimetableModel(problem, model);
        TravelRoutes routes = new TravelRoutes(model, timetable, problem);
        TimetableCosts costs = new TimetableCosts(timetable, routes);
        Optional<Schedule> best = Optional.empty();
        boolean provenBest = true;
        for (LinearExpr cost : costs.levels()) {
            model.clearObjective();
            model.minimize(cost);
            CpSolver solver = newSolver();
            CpSolverStatus status = solver.solve(model);
            warnIfClockStopped(solver, status, costs.levels().indexOf(cost) + 1);
            if (status == CpSolverStatus.UNKNOWN) {
                // Out of time before any answer at this weight: keep the weights above it.
                return best.map(found -> withProvenBest(found, false))
                        .orElseThrow(() -> new NoScheduleFoundException(status.name()));
            }
            if (status != CpSolverStatus.OPTIMAL && status != CpSolverStatus.FEASIBLE) {
                throw new IllegalStateException("Timetable model broken; solver status "
                        + status);
            }
            provenBest &= status == CpSolverStatus.OPTIMAL;
            model.addLessOrEqual(cost, solver.value(cost));
            timetable.hintFrom(solver);
            routes.hintFrom(solver);
            best = Optional.of(TimetableReader.read(timetable, solver, costs.scoreFrom(solver),
                    provenBest));
        }
        return best.orElseThrow();
    }

    /** Logs when the clock, not the work limit, stopped the solver: the answer may vary. */
    private void warnIfClockStopped(CpSolver solver, CpSolverStatus status, int weight) {
        if (status != CpSolverStatus.OPTIMAL && solver.wallTime() >= secondsPerWeight) {
            LOG.warn("Clock safety net reached after {} s ({} units of work, status {}) on the "
                    + "weight {} of 4; this timetable may differ from run to run",
                    solver.wallTime(), solver.response().getDeterministicTime(), status, weight);
        }
    }

    private CpSolver newSolver() {
        CpSolver solver = new CpSolver();
        solver.getParameters()
                .setNumWorkers(workers)
                .setInterleaveSearch(workers > 1)
                .setRandomSeed(RANDOM_SEED)
                // Probing in presolve costs most of the work budget on models with many alike
                // students and leaves none for the search; the search finds the same answers.
                .setCpModelProbingLevel(NO_PROBING_IN_PRESOLVE)
                .setMaxDeterministicTime(workPerWeight)
                .setMaxTimeInSeconds(secondsPerWeight);
        return solver;
    }

    private static Schedule withProvenBest(Schedule schedule, boolean provenBest) {
        return new Schedule(schedule.lessons(), schedule.unplaced(), schedule.score(),
                provenBest);
    }
}
