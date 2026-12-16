package gr.skam.tutor.service;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ProblemCode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Collects every problem in one submission, so the caller learns about all of them at once.
 *
 * <p>Each service creates one, adds Bean Validation results and its own cross-record checks,
 * and calls {@link #throwIfAny()} before writing anything. Not thread-safe; never shared.
 */
final class Problems {

    // Hibernate Validator names the element of a list "<list element>" in the path.
    private static final String LIST_ELEMENT = ".<list element>";

    private static final Pattern INDEX = Pattern.compile("\\[(\\d+)]");

    private final List<DataProblem> found = new ArrayList<>();

    void add(String field, ProblemCode code) {
        found.add(new DataProblem(field, code));
    }

    /**
     * Runs Bean Validation on the input and records each violation.
     *
     * <p>The validator returns a set in no fixed order, so violations are sorted: by field,
     * with list indexes compared as numbers ({@code [2]} before {@code [10]}), then by code.
     *
     * @throws NullPointerException if {@code input} is {@code null}
     */
    void validate(Validator validator, Object input) {
        Objects.requireNonNull(input, "input");
        validator.validate(input).stream()
                .map(violation -> new DataProblem(field(violation), codeOf(violation)))
                .sorted(Comparator.comparing((DataProblem problem) -> sortKey(problem.field()))
                        .thenComparing(DataProblem::code))
                .forEach(found::add);
    }

    /**
     * Turns a submitted window into an interval, or records why it cannot be one.
     *
     * @return the interval, or empty if the window is invalid (already recorded) or has a
     *         missing part (left to Bean Validation, which reports it as REQUIRED)
     */
    Optional<WeeklyInterval> interval(String field, WindowInput input) {
        if (input == null || input.day() == null || input.start() == null
                || input.end() == null) {
            return Optional.empty();
        }
        if (!input.end().isAfter(input.start())) {
            add(field, ProblemCode.END_NOT_AFTER_START);
            return Optional.empty();
        }
        if (!WeeklyInterval.isOnStep(input.start()) || !WeeklyInterval.isOnStep(input.end())) {
            add(field, ProblemCode.NOT_ON_QUARTER_HOUR);
            return Optional.empty();
        }
        return Optional.of(new WeeklyInterval(input.day(), input.start(), input.end()));
    }

    /**
     * Turns a submitted list of windows into intervals, keyed by their position in the list.
     *
     * @return the valid windows by index, in list order; problems recorded for the rest
     */
    Map<Integer, WeeklyInterval> intervals(String listName, List<WindowInput> inputs) {
        Map<Integer, WeeklyInterval> valid = new LinkedHashMap<>();
        for (int i = 0; i < inputs.size(); i++) {
            int index = i;
            interval(listName + "[" + i + "]", inputs.get(i))
                    .ifPresent(interval -> valid.put(index, interval));
        }
        return valid;
    }

    /** Records OVERLAPPING for each window that overlaps an earlier one of the same list. */
    void flagOverlaps(String listName, Map<Integer, WeeklyInterval> intervals) {
        List<WeeklyInterval> earlier = new ArrayList<>();
        intervals.forEach((index, interval) -> {
            if (earlier.stream().anyMatch(interval::overlaps)) {
                add(listName + "[" + index + "]", ProblemCode.OVERLAPPING);
            }
            earlier.add(interval);
        });
    }

    /**
     * Throws if any problem was recorded.
     *
     * @throws InvalidScheduleDataException with every problem found
     */
    void throwIfAny() {
        if (!found.isEmpty()) {
            throw new InvalidScheduleDataException(found);
        }
    }

    private static String field(ConstraintViolation<?> violation) {
        return violation.getPropertyPath().toString().replace(LIST_ELEMENT, "");
    }

    // Pads each list index to six digits, so plain text order is numeric order.
    private static String sortKey(String field) {
        return INDEX.matcher(field)
                .replaceAll(match -> "[%06d]".formatted(Integer.parseInt(match.group(1))));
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
