package gr.skam.tutor.exception;

import java.time.Duration;

/**
 * Thrown when a teacher asked for more emails with a personal link than one student, or all of
 * them together, may get in a day. Nothing was sent, and the last link stays. Mapped to HTTP
 * 429.
 */
public class TooManyEmailsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Duration retryAfter;

    /**
     * Creates the exception.
     *
     * @param teacherId the teacher who was refused, for the log
     * @param retryAfter how long to wait before asking again
     */
    public TooManyEmailsException(Long teacherId, Duration retryAfter) {
        super("Teacher " + teacherId + " asked for too many emails with a link");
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
