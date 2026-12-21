package gr.skam.tutor.exception;

/**
 * Thrown when a form has had too many tries of emails today: until the next day, or until the
 * teacher makes a new link, it takes no new student and no new email. Mapped to HTTP 409.
 */
public class FormPausedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param teacherId the teacher, for the log
     */
    public FormPausedException(Long teacherId) {
        super("The form of teacher " + teacherId + " is paused for today");
    }
}
