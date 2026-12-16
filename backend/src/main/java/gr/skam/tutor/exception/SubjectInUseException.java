package gr.skam.tutor.exception;

/**
 * Thrown when a teacher tries to delete a subject that students still take.
 *
 * <p>The teacher must first remove the subject from those students, so no student loses a
 * subject by accident. Will be mapped to HTTP 409.
 */
public class SubjectInUseException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final long students;

    /**
     * Creates the exception.
     *
     * @param students how many students take the subject; at least one
     */
    public SubjectInUseException(long students) {
        super("Subject is taken by " + students + " student(s)");
        this.students = students;
    }

    /**
     * Returns how many students take the subject, for the message shown to the teacher.
     *
     * @return the number of students, at least one
     */
    public long getStudents() {
        return students;
    }
}
