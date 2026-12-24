package gr.skam.tutor.exception;

/**
 * Thrown when what the teacher acted on changed under the request. For one more alternative: a
 * new build replaced the timetables, another request added an alternative first, or a deletion
 * took lessons out of the best one; building again is the way on. For emails with the hours:
 * other students have to be told than the teacher saw; looking again is. Mapped to HTTP 409.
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
