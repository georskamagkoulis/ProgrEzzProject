package gr.skam.tutor.exception;

/**
 * Thrown when a student fills in the form of a teacher who already has as many students as
 * allowed, or the teacher adds one more. Only someone filling it in with made-up names gets
 * there. Mapped to HTTP 409.
 */
public class FormFullException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param teacherId the teacher, for the log
     */
    public FormFullException(Long teacherId) {
        super("Teacher " + teacherId + " has as many students as allowed");
    }
}
