package gr.skam.tutor.engine;

/**
 * Thrown when the solver ran out of time before finding any timetable.
 *
 * <p>Placing nothing is always allowed, so this never means "the data has no solution"; it
 * means the problem is too large for the time limit.
 */
public class NoScheduleFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param status the solver's final status, for the log
     */
    public NoScheduleFoundException(String status) {
        super("The solver found no timetable within its time limit; status " + status);
    }
}
