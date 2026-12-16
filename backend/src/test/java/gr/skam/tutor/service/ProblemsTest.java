package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ProblemCode;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static gr.skam.tutor.service.ServiceTestConfig.problemsOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProblemsTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    /** A field with two constraints, to check that their order is fixed. */
    private record Code(@Size(max = 3) @Pattern(regexp = "[A-Z]+") String value) {
    }

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private static List<DataProblem> validate(Object input) {
        Problems problems = new Problems();
        problems.validate(validator, input);
        return problemsOf(problems::throwIfAny);
    }

    @Test
    void violationsOfOneFieldComeInCodeOrder() {
        assertThat(validate(new Code("abcd"))).containsExactly(
                new DataProblem("value", ProblemCode.TOO_LONG),
                new DataProblem("value", ProblemCode.INVALID));
    }

    @Test
    void nothingIsThrownWithoutProblems() {
        Problems problems = new Problems();
        problems.validate(validator, new Code("ABC"));

        problems.throwIfAny();

        assertThat(problems).isNotNull();
    }

    @Test
    void anExceptionNeedsAtLeastOneProblem() {
        List<DataProblem> none = List.of();

        assertThatThrownBy(() -> new InvalidScheduleDataException(none))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
