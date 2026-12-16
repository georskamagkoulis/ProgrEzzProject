package gr.skam.tutor.exception;

import java.io.Serializable;
import java.util.Objects;

/**
 * One problem in submitted data: which field, and what is wrong with it.
 *
 * @param field the path of the field, such as {@code email} or {@code preferences[2]}
 * @param code what is wrong
 */
public record DataProblem(String field, ProblemCode code) implements Serializable {

    /**
     * Checks that both parts are present.
     *
     * @throws NullPointerException if any component is {@code null}
     */
    public DataProblem {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(code, "code");
    }
}
