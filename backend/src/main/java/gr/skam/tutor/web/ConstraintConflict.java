package gr.skam.tutor.web;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * What it means when the database refuses a write that passed the checks of the service. Two
 * requests at the same moment, such as a double tap, can both pass them.
 */
final class ConstraintConflict {

    /** The values a person types that must be unique, by the constraint that guards them. */
    private static final Map<String, String> FIELDS_BY_CONSTRAINT = Map.of(
            "uq_student_email", "email",
            "uq_subject_name", "name",
            "uq_region_teacher_name", "name");

    private ConstraintConflict() {
        // Static helper only.
    }

    /**
     * Finds the field whose value was taken meanwhile.
     *
     * @return the problem, as the service would have reported it a moment later; empty if
     *         another constraint was broken
     */
    static Optional<DataProblem> duplicate(DataIntegrityViolationException refused) {
        // H2 adds its own prefix and suffix to the name, and writes it in either case.
        String constraint = constraintName(refused).toLowerCase(Locale.ROOT);
        return FIELDS_BY_CONSTRAINT.entrySet().stream()
                .filter(entry -> constraint.contains(entry.getKey()))
                .map(entry -> new DataProblem(entry.getValue(), ProblemCode.DUPLICATE))
                .findFirst();
    }

    /**
     * Tells whether another request explains the refusal: it took a value, or deleted
     * something. A missing or forbidden value, on the other hand, is a bug of ours.
     */
    static boolean isFromAnotherRequest(DataIntegrityViolationException refused) {
        return violation(refused)
                .map(ConstraintViolationException::getKind)
                .filter(kind -> kind == ConstraintKind.UNIQUE
                        || kind == ConstraintKind.FOREIGN_KEY)
                .isPresent();
    }

    /** The broken constraint, for the log; empty text if the database did not name one. */
    static String constraintName(DataIntegrityViolationException refused) {
        return violation(refused)
                .map(ConstraintViolationException::getConstraintName)
                .orElse("");
    }

    private static Optional<ConstraintViolationException> violation(
            DataIntegrityViolationException refused) {
        return Optional.ofNullable(refused.getCause())
                .filter(ConstraintViolationException.class::isInstance)
                .map(ConstraintViolationException.class::cast);
    }
}
