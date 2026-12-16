package gr.skam.tutor.exception;

import java.util.List;

/**
 * Thrown when submitted data breaks one or more rules; lists every problem found, not only
 * the first, so a form can mark all wrong fields at once.
 *
 * <p>Will be mapped to HTTP 400 when the API is added. Nothing has been saved when it is
 * thrown: the service checks everything before writing.
 */
public class InvalidScheduleDataException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    // List.copyOf of serializable records: serializable in practice, though List is not
    // declared Serializable.
    private final List<DataProblem> problems;

    /**
     * Creates the exception.
     *
     * @param problems every problem found; at least one
     * @throws IllegalArgumentException if {@code problems} is empty
     */
    public InvalidScheduleDataException(List<DataProblem> problems) {
        super("Invalid data: " + problems);
        if (problems.isEmpty()) {
            throw new IllegalArgumentException("At least one problem is required");
        }
        this.problems = List.copyOf(problems);
    }

    /**
     * Returns the problems found.
     *
     * @return an unmodifiable list, in the order the fields were checked
     */
    public List<DataProblem> getProblems() {
        return problems;
    }
}
