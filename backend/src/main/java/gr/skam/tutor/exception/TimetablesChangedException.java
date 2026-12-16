package gr.skam.tutor.exception;

/**
 * Thrown when the teacher's timetables changed under a request for one more alternative: a
 * new build replaced them, another request added an alternative first, or a deletion took
 * lessons out of the best timetable. Building again is the way on. Will be mapped to HTTP 409.
 */
public class TimetablesChangedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param reason what changed, for the log; no personal data
     */
    public TimetablesChangedException(String reason) {
        super("Timetables changed: " + reason);
    }
}
