package gr.skam.tutor.exception;

/**
 * Thrown when a record does not exist or belongs to another teacher.
 *
 * <p>Both cases give the same exception on purpose: telling them apart would let a teacher
 * learn which ids other teachers use. Will be mapped to HTTP 404.
 */
public class ResourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param what the kind of record and its id, such as {@code "student 42"}; no personal data
     */
    public ResourceNotFoundException(String what) {
        super("Not found: " + what);
    }
}
