package gr.skam.tutor.engine;

import java.util.Optional;

import com.google.ortools.Loader;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import com.google.ortools.sat.LinearExpr;

/**
 * Rearranges a week with the OR-Tools CP-SAT solver, one weight at a time, as
 * {@link CpSatScheduler} builds a timetable: each weight is minimized, then fixed as a rule
 * ("no worse than this") before the next.
 *
 * <p>The model is one week of lessons that mostly stay, so it is small, and the solver starts
 * from the week as it stands. One worker: like an alternative's, that first hint is partial
 * (no routes), and with such hints several workers crashed OR-Tools 9.15.
 *
 * <p>Stateless and safe to share between threads; every call builds its own model.
 */
public final class CpSatRearranger implements Rearranger {

    // A week of 40 lessons that mostly stay: far less work than a build needs.
    private static final double WORK_PER_WEIGHT = 2.0;
    private static final double SECONDS_PER_WEIGHT = 30.0;
    private static final int WORKERS = 1;

    @Override
    public Rearrangement rearrange(WeekChange change) {
        Loader.loadNativeLibraries();
        CpModel cp = new CpModel();
        WeekModel week = new WeekModel(cp, change);
        week.hintTheWeekAsItStands();
        Optional<Rearrangement> best = Optional.empty();
        boolean provenBest = true;
        for (LinearExpr cost : week.costs().levels()) {
            cp.clearObjective();
            cp.minimize(cost);
            CpSolver solver = SolverSettings.newSolver(WORK_PER_WEIGHT, WORKERS,
                    SECONDS_PER_WEIGHT);
            CpSolverStatus status = solver.solve(cp);
            if (status == CpSolverStatus.UNKNOWN && best.isPresent()) {
                // Out of work at this weight: keep the weights above it.
                return withProvenBest(best.get(), false);
            }
            if (status != CpSolverStatus.OPTIMAL && status != CpSolverStatus.FEASIBLE) {
                // Infeasible only if the week as it stands breaks today's rules: each later
                // weight keeps the answer of the one before.
                throw new NoScheduleFoundException(status.name());
            }
            provenBest &= status == CpSolverStatus.OPTIMAL;
            cp.addLessOrEqual(cost, solver.value(cost));
            week.hintFrom(solver);
            best = Optional.of(WeekReader.read(week, solver, provenBest));
        }
        return best.orElseThrow();
    }

    private static Rearrangement withProvenBest(Rearrangement week, boolean provenBest) {
        return new Rearrangement(week.lessons(), week.makeUps(), week.moves(), week.noMakeUp(),
                week.score(), provenBest);
    }
}
