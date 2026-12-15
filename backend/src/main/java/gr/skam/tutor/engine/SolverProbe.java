package gr.skam.tutor.engine;

/**
 * Answers whether the scheduling solver can run on this machine.
 *
 * <p>An interface so that callers (such as the health endpoint) depend on the question, not on
 * OR-Tools: tests can pass a probe that fails on purpose, which the real solver never does.
 */
@FunctionalInterface
public interface SolverProbe {

    /**
     * Runs a check of the solver and reports the result.
     *
     * @return {@code true} if the solver ran and gave the expected answer, {@code false} if it
     *         ran but gave a wrong answer or no answer within its time limit
     * @throws UnsatisfiedLinkError if the native solver libraries cannot be loaded
     * @throws RuntimeException if the native libraries cannot be extracted to a temporary
     *                          folder, for example on a read-only file system
     */
    boolean solverWorks();
}
