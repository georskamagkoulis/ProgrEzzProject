package gr.skam.tutor.engine;

import java.util.Optional;

import com.google.ortools.Loader;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import com.google.ortools.sat.LinearExpr;

/**
 * Builds timetables with the OR-Tools CP-SAT solver, one weight at a time.
 *
 * <p>The weights are strictly ordered (placement, then alone or in a group, then preferred
 * times with the last year of upper high school counted more). The solver runs once per
 * weight: it minimizes the cost of that weight, then the best value found is fixed as a rule
 * ("no worse than this") before the next weight is minimized. A lower weight can therefore
 * never be bought with a higher one, with no need for huge multipliers that slow the solver.
 * Each run starts from the previous answer (a hint), so it only has to improve on it.
 *
 * <p>Deterministic: one solver thread, a fixed random seed, and a limit on the solver's own
 * count of work ("deterministic time", in units close to seconds on a typical machine)
 * instead of the clock. The work limit stops the solver first, so the same problem gives the
 * same timetable on any machine and under any load. The clock limit is a safety net, set well
 * above the work limit, that only a machine much slower than usual reaches.
 *
 * <p>Stateless and safe to share between threads; every call builds its own model.
 */
public final class CpSatScheduler implements Scheduler {

    // Per weight. With the travel weight of the next step, four weights: at most 12 units of
    // work, and 20 seconds even if the safety net is reached every time.
    private static final double DEFAULT_WORK_PER_WEIGHT = 3.0;
    private static final double DEFAULT_SECONDS_PER_WEIGHT = 5.0;
    private static final int SOLVER_THREADS = 1;
    private static final int RANDOM_SEED = 42;
    private static final int NO_PROBING_IN_PRESOLVE = 0;

    private final double workPerWeight;
    private final double secondsPerWeight;

    /** Creates the scheduler with the production limits. */
    public CpSatScheduler() {
        this(DEFAULT_WORK_PER_WEIGHT, DEFAULT_SECONDS_PER_WEIGHT);
    }

    // Visible for testing: tiny limits reach the paths of a solver that runs out of time.
    CpSatScheduler(double workPerWeight, double secondsPerWeight) {
        this.workPerWeight = workPerWeight;
        this.secondsPerWeight = secondsPerWeight;
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalStateException if the solver calls the model invalid or without any
     *         timetable, though placing nothing always is one: a bug in the model, not the data
     */
    @Override
    public Schedule schedule(ScheduleProblem problem) {
        Loader.loadNativeLibraries();
        CpModel model = new CpModel();
        TimetableModel timetable = new TimetableModel(problem, model);
        TimetableCosts costs = new TimetableCosts(timetable);
        Optional<Schedule> best = Optional.empty();
        boolean provenBest = true;
        for (LinearExpr cost : costs.levels()) {
            model.clearObjective();
            model.minimize(cost);
            CpSolver solver = newSolver();
            CpSolverStatus status = solver.solve(model);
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
            best = Optional.of(TimetableReader.read(timetable, solver, costs.scoreFrom(solver),
                    provenBest));
        }
        return best.orElseThrow();
    }

    private CpSolver newSolver() {
        CpSolver solver = new CpSolver();
        solver.getParameters()
                .setNumWorkers(SOLVER_THREADS)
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
