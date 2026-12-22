package gr.skam.tutor.exception;

/**
 * Thrown when the teacher chooses a timetable that needs rebuilding, without saying they
 * accept it: a deletion took lessons or students out of it. The app asks the teacher and sends
 * the choice again (stage 5 decision 2). Mapped to HTTP 409.
 */
public class RebuildNeededException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param timetableId the timetable chosen, for the log
     */
    public RebuildNeededException(Long timetableId) {
        super("Timetable " + timetableId + " needs rebuilding; not accepted");
    }
}
