package gr.skam.tutor.service;

import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ServiceTestConfig.problemsOf;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(ServiceTestConfig.class)
class TeacherServiceTest {

    private final TeacherService service;
    private final TeacherRepository teachers;

    TeacherServiceTest(TeacherService service, TeacherRepository teachers) {
        this.service = service;
        this.teachers = teachers;
    }

    @Test
    void registersWithTrimmedNameNormalizedEmailAndTheClockTime() {
        Long id = service.register(new TeacherInput("  Μαρία  ", " Maria@Example.GR "));

        Teacher saved = teachers.findById(id).orElseThrow();
        assertThat(saved.getDisplayName()).isEqualTo("Μαρία");
        assertThat(saved.getEmail()).isEqualTo("maria@example.gr");
        assertThat(saved.getCreatedAt()).isEqualTo(ServiceTestConfig.NOW);
    }

    @Test
    void refusesAnEmailAlreadyTakenInAnyCase() {
        service.register(new TeacherInput("Μαρία", "maria@example.gr"));

        assertThat(problemsOf(() -> service.register(
                new TeacherInput("Άλλη", "MARIA@example.gr"))))
                .containsExactly(new DataProblem("email", ProblemCode.DUPLICATE));
    }

    @Test
    void reportsEveryInvalidFieldAtOnce() {
        assertThat(problemsOf(() -> service.register(new TeacherInput(" ", "not-an-email"))))
                .containsExactlyInAnyOrder(
                        new DataProblem("displayName", ProblemCode.REQUIRED),
                        new DataProblem("email", ProblemCode.INVALID_EMAIL));
    }
}
