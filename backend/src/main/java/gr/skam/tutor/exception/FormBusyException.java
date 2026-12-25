package gr.skam.tutor.exception;

import java.time.Duration;

/**
 * Thrown when a form took as many answers as it may in an hour. Nothing was stored, and the
 * same answer can be sent again later. Mapped to HTTP 429.
 */
public class FormBusyException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Duration retryAfter;

    /**
     * Creates the exception.
     *
     * @param teacherId whose form it is, for the log
     * @param retryAfter how long to wait before sending the answer again
     */
    public FormBusyException(Long teacherId, Duration retryAfter) {
        super("The form of teacher " + teacherId + " took all its answers of the hour");
        this.retryAfter = retryAfter;
    }

    /**
     * Tells how long to wait before sending the answer again.
     *
     * @return the wait; positive
     */
    public Duration getRetryAfter() {
        return retryAfter;
    }
}
