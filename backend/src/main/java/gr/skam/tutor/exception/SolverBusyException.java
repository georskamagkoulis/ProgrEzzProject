package gr.skam.tutor.exception;

import java.time.Duration;

/**
 * Thrown when a rearranged week cannot be worked out right now: the same teacher already waits
 * for one, or too many other teachers do. This request saved nothing; the one it met may still
 * save. Mapped to HTTP 429.
 */
public class SolverBusyException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Duration retryAfter;

    /**
     * Creates the exception.
     *
     * @param teacherId the teacher who was refused, for the log
     * @param retryAfter how long to wait before asking again
     */
    public SolverBusyException(Long teacherId, Duration retryAfter) {
        super("No turn at the solver for teacher " + teacherId);
        this.retryAfter = retryAfter;
    }

    /**
     * Tells how long to wait before asking again.
     *
     * @return the wait; positive
     */
    public Duration getRetryAfter() {
        return retryAfter;
    }
}
