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
 * missing system library), every scheduling request would fail. This check finds that out
 * at startup and in the health endpoint instead of on the teacher's first "make timetable".
 *
 * <p>Plain Java with no Spring dependency, like the rest of the engine package, so it can be
 * tested without an application context.
 */
public final class SolverCheck {

    private static final long SUM = 3;
    private static final long DIFFERENCE = 1;
    private static final long EXPECTED_X = 2;
    private static final long EXPECTED_Y = 1;

    private SolverCheck() {
        // Static helper only.
    }

    /**
     * Solves a tiny model whose only solution is known and checks the answer.
     *
     * <p>The model is {@code x + y = 3} and {@code x - y = 1} with {@code x, y} in
     * {@code [0, 3]}; its only solution is {@code x = 2, y = 1}. Loading the native
     * libraries is idempotent, so calling this method repeatedly is cheap after the first
     * call (a few milliseconds).
     *
     * @return {@code true} if the solver proved the model optimal and returned the expected
     *         values
     * @throws UnsatisfiedLinkError if the native OR-Tools libraries cannot be loaded on
     *                              this platform
     */
    public static boolean solverWorks() {
        Loader.loadNativeLibraries();

        CpModel model = new CpModel();
        IntVar x = model.newIntVar(0, SUM, "x");
        IntVar y = model.newIntVar(0, SUM, "y");
        model.addEquality(LinearExpr.sum(new IntVar[] {x, y}), SUM);
        model.addEquality(LinearExpr.weightedSum(new IntVar[] {x, y}, new long[] {1, -1}),
                DIFFERENCE);

        CpSolver solver = new CpSolver();
        CpSolverStatus status = solver.solve(model);
        return status == CpSolverStatus.OPTIMAL
                && solver.value(x) == EXPECTED_X
                && solver.value(y) == EXPECTED_Y;
    }
}
