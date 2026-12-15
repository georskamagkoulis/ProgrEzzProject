package gr.skam.tutor.engine;

import com.google.ortools.Loader;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import com.google.ortools.sat.IntVar;
import com.google.ortools.sat.LinearExpr;

/**
 * Proves that the OR-Tools CP-SAT solver can be loaded and run on this machine.
 *
 * <p>OR-Tools is a C++ library: the Java API is a thin wrapper, and the jar carries native
 * libraries for each operating system. If they cannot be loaded (unsupported OS or CPU,
 * missing system library, read-only temporary folder), every scheduling request would fail.
 * The health endpoint runs this check, so the problem shows up there instead of on the
 * teacher's first "make timetable".
 *
 * <p>Plain Java with no Spring dependency, like the rest of the engine package, so it can be
 * tested without an application context. Stateless and safe to call from several threads.
 */
public final class SolverCheck implements SolverProbe {

    private static final long SUM = 3;
    private static final long DIFFERENCE = 1;
    private static final long EXPECTED_X = 2;
    private static final long EXPECTED_Y = 1;

    // The limits stop a broken solver from using every core or hanging a health request; they
    // do not measure speed. The model solves in milliseconds on an idle machine, but on a
    // 2-core laptop or a shared CI runner busy starting Spring, 1 second was not always enough.
    private static final double MAX_SOLVE_SECONDS = 10.0;
    private static final int SOLVER_THREADS = 1;

    /**
     * Solves a tiny model whose only solution is known and checks the answer.
     *
     * <p>The model is {@code x + y = 3} and {@code x = y + 1} with {@code x, y} in
     * {@code [0, 3]}; its only solution is {@code x = 2, y = 1}. The solver runs on one
     * thread for at most ten seconds. Loading the native libraries happens once per JVM;
     * later calls only build and solve the model.
     *
     * @return {@code true} if the solver proved the model optimal and returned the expected
     *         values, {@code false} otherwise (including a timeout)
     * @throws UnsatisfiedLinkError if the native OR-Tools libraries cannot be loaded on
     *                              this platform
     * @throws RuntimeException if the native libraries cannot be extracted to a temporary
     *                          folder
     */
    @Override
    public boolean solverWorks() {
        Loader.loadNativeLibraries();

        CpModel model = new CpModel();
        IntVar x = model.newIntVar(0, SUM, "x");
        IntVar y = model.newIntVar(0, SUM, "y");
        model.addEquality(LinearExpr.newBuilder().add(x).add(y).build(), SUM);
        model.addEquality(x, LinearExpr.newBuilder().add(y).add(DIFFERENCE).build());

        CpSolver solver = new CpSolver();
        solver.getParameters()
                .setMaxTimeInSeconds(MAX_SOLVE_SECONDS)
                .setNumWorkers(SOLVER_THREADS);
        CpSolverStatus status = solver.solve(model);
        return status == CpSolverStatus.OPTIMAL
                && solver.value(x) == EXPECTED_X
                && solver.value(y) == EXPECTED_Y;
    }
}
