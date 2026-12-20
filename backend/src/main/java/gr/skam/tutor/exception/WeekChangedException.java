package gr.skam.tutor.exception;

import java.time.LocalDate;

/**
 * Thrown when the week a teacher confirms is no longer the one they saw: the week was changed
 * meanwhile (a double press changes it too), or other data changed and the proposal would be
 * another one. Nothing is saved; the teacher should look at the new proposal. Will be mapped to
 * HTTP 409.
 */
public class WeekChangedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param weekStart the Monday of the week
     */
    public WeekChangedException(LocalDate weekStart) {
        super("The week of " + weekStart + " changed since it was proposed");
    }
}
