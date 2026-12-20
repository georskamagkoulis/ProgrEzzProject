package gr.skam.tutor.exception;

import java.io.Serializable;
import java.lang.annotation.Annotation;
import java.util.Objects;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * One problem in submitted data: which field, and what is wrong with it.
 *
 * @param field the path of the field, such as {@code email} or {@code preferences[2]}
 * @param code what is wrong
 */
public record DataProblem(String field, ProblemCode code) implements Serializable {

    // Hibernate Validator names the element of a list "<list element>" in the path.
    private static final String LIST_ELEMENT = ".<list element>";

    /**
     * Checks that both parts are present.
     *
     * @throws NullPointerException if any component is {@code null}
     */
    public DataProblem {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(code, "code");
    }

    /**
     * Translates a Bean Validation result.
     *
     * @param violation the broken constraint; must not be {@code null}
     * @return the same problem, with the field's path as the client knows it
     */
    public static DataProblem of(ConstraintViolation<?> violation) {
        String path = violation.getPropertyPath().toString();
        return new DataProblem(path.replace(LIST_ELEMENT, ""), codeOf(violation));
    }

    private static ProblemCode codeOf(ConstraintViolation<?> violation) {
        Annotation constraint = violation.getConstraintDescriptor().getAnnotation();
        if (constraint instanceof NotNull || constraint instanceof NotBlank
                || constraint instanceof NotEmpty) {
            return ProblemCode.REQUIRED;
        }
        if (constraint instanceof Min || constraint instanceof Max) {
            return ProblemCode.OUT_OF_RANGE;
        }
        if (constraint instanceof Size) {
            return ProblemCode.TOO_LONG;
        }
        if (constraint instanceof Email) {
            return ProblemCode.INVALID_EMAIL;
        }
        return ProblemCode.INVALID;
    }
}
