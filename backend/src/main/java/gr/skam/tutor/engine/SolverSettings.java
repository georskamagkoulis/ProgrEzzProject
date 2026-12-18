package gr.skam.tutor.engine;

import com.google.ortools.sat.CpSolver;

/**
 * The CP-SAT settings every solve of the engine shares: a fixed seed, a limit on the solver's
 * own count of work, and the clock only as a safety net, so that the same model gives the
 * same answer.
 */
final class SolverSettings {

    private static final int RANDOM_SEED = 42;
    private static final int NO_PROBING_IN_PRESOLVE = 0;

    private SolverSettings() {
        // Static helper only.
    }

    /**
     * A solver with the shared settings.
     *
     * @param work the deterministic work limit
     * @param workers how many workers search; above one, in interleaved mode, which keeps the
     *                answer independent of their order of finishing
     * @param seconds the clock safety net, well above what the work limit needs
     * @return a new solver
     */
    static CpSolver newSolver(double work, int workers, double seconds) {
        CpSolver solver = new CpSolver();
        solver.getParameters()
                .setNumWorkers(workers)
                .setInterleaveSearch(workers > 1)
                .setRandomSeed(RANDOM_SEED)
                // Probing in presolve costs most of the work budget on models with many alike
                // students and leaves none for the search; the search finds the same answers.
                .setCpModelProbingLevel(NO_PROBING_IN_PRESOLVE)
                .setMaxDeterministicTime(work)
                .setMaxTimeInSeconds(seconds);
        return solver;
    }
}
