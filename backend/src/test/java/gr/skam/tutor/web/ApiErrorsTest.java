package gr.skam.tutor.web;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import gr.skam.tutor.entity.LoginCode;
import gr.skam.tutor.entity.Subject;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.LoginCodeRepository;
import gr.skam.tutor.repository.SubjectRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Refusals of the real database, H2 or PostgreSQL, which name their constraints differently.
 * Over HTTP the service's own check usually comes first, so they are made directly here.
 */
@DataJpaTest
@ExtendWith(OutputCaptureExtension.class)
class ApiErrorsTest {

    private final ApiErrors errors = new ApiErrors();
    private final TeacherRepository teachers;
    private final SubjectRepository subjects;
    private final LoginCodeRepository codes;

    ApiErrorsTest(TeacherRepository teachers, SubjectRepository subjects,
            LoginCodeRepository codes) {
        this.teachers = teachers;
        this.subjects = subjects;
        this.codes = codes;
    }

    private static Teacher teacher() {
        return new Teacher("Μαρία", "api-errors@example.gr", Instant.parse("2026-09-07T08:00:00Z"));
    }

    private Map<String, Object> answerTo(ThrowingCallable write, int status) {
        DataIntegrityViolationException refused =
                catchThrowableOfType(DataIntegrityViolationException.class, write);
        ProblemDetail answer = errors.refusedByTheDatabase(refused);
        assertThat(answer.getStatus()).isEqualTo(status);
        assertThat(answer.getDetail()).isNull();
        return answer.getProperties();
    }

    @Test
    void aNameTakenAtTheSameMomentIsADuplicate() {
        Teacher teacher = teachers.saveAndFlush(teacher());
        subjects.saveAndFlush(new Subject(teacher, "Αρχαία"));

        assertThat(answerTo(() -> subjects.saveAndFlush(new Subject(teacher, "Αρχαία")), 400))
                .containsEntry("code", ErrorCode.INVALID_DATA)
                .containsEntry("problems",
                        List.of(new DataProblem("name", ProblemCode.DUPLICATE)));
    }

    @Test
    void anyOtherUniqueValueTakenMeanwhileIsAConflict(CapturedOutput log) {
        teachers.saveAndFlush(teacher());

        assertThat(answerTo(() -> teachers.saveAndFlush(teacher()), 409))
                .containsEntry("code", ErrorCode.CHANGED_MEANWHILE);
        assertThat(log.getAll()).doesNotContain("api-errors@example.gr");
    }

    /** The teacher was deleted after they were found. */
    @Test
    void somethingDeletedMeanwhileIsAConflict() {
        LoginCode orphan = new LoginCode(-1L, "request", "hash", Instant.EPOCH);

        assertThat(answerTo(() -> codes.save(orphan), 409))
                .containsEntry("code", ErrorCode.CHANGED_MEANWHILE);
    }

    /** Our own bug, so it must not look like something the teacher can repeat. */
    @Test
    void aValueTheDatabaseForbidsIsAFaultOfTheServer(CapturedOutput log) {
        String name = "Μαρία".repeat(21);
        Teacher tooLong = new Teacher(name, "long@example.gr", Instant.EPOCH);

        assertThat(answerTo(() -> teachers.saveAndFlush(tooLong), 500))
                .containsEntry("code", ErrorCode.SERVER_ERROR);
        // H2 escapes Greek letters in its message, so look for the code of the first one too.
        assertThat(log.getAll()).contains("The database refused a value")
                .doesNotContain("Μαρία", "\\039c");
    }

    @Test
    void anUnforeseenExceptionSaysNothingAboutItself() {
        ProblemDetail answer = errors.unexpected(new IllegalStateException("teacher 42"));

        assertThat(answer.getStatus()).isEqualTo(500);
        assertThat(answer.toString()).doesNotContain("42");
    }
}
