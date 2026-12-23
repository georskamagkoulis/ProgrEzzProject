package gr.skam.tutor.engine;

/**
 * Thrown when the solver has no timetable, or no rearranged week, to give.
 *
 * <p>For a timetable it means that the problem is too large for the work limit: placing nothing
 * is always allowed, so there is always a solution. A week starts from lessons already placed,
 * so there it may also mean that not even the week as it stands obeys the rules with today's
 * data, such as new hours of the tutoring school.
 */
public class NoScheduleFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param status the solver's final status, for the log
     */
    public NoScheduleFoundException(String status) {
        super("The solver found no timetable or week; status " + status);
    }
}
