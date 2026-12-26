package gr.skam.tutor.engine;

/**
 * Thrown before the solver starts, when the students could have lessons in so many ways that
 * the model would not fit in the server's memory. Fewer students or fewer preferred hours help;
 * trying again does not.
 */
public class TooManyOptionsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param students how many students the problem has, for the log
     * @param limit the largest model allowed, in yes/no variables
     */
    public TooManyOptionsException(int students, long limit) {
        super("The options of " + students + " students need more than " + limit
                + " variables");
    }
}
