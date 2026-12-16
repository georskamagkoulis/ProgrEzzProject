package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;

import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.engine.Learner;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The engine's input built on committed data, outside any test transaction.
 *
 * <p>{@link ScheduleProblemLoader#load} is package-private, and Spring adds a transaction only
 * where its proxy can intercept the call; since Spring 6 class-based proxies intercept
 * non-public methods too. This test is the proof: without a transaction of its own, the
 * loader would read each student's subjects and preferences after the session had closed,
 * and Hibernate would throw {@code LazyInitializationException}. See {@link
 * CommittedReadsTest} for why a test transaction would hide that.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedEngineInputTest {

    private static final String EMAIL = "committed-engine@example.gr";

    private final ScheduleProblemLoader loader;
    private final LessonSetupService lessons;
    private final StudentFixtures fixtures;
    private final TeacherRepository teacherRecords;
    private final JdbcClient jdbc;

    private Long teacherId;

    CommittedEngineInputTest(ScheduleProblemLoader loader, LessonSetupService lessons,
            StudentFixtures fixtures, TeacherRepository teacherRecords, JdbcClient jdbc) {
        this.loader = loader;
        this.lessons = lessons;
        this.fixtures = fixtures;
        this.teacherRecords = teacherRecords;
        this.jdbc = jdbc;
    }

    @BeforeEach
    void createTeacher() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    @Test
    void theLoaderReadsEveryStudentListInsideItsOwnTransaction() {
        Long subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");

        Learner learner = loader.load(teacherId).learners().getFirst();

        assertThat(learner.courses()).hasSize(1);
        assertThat(learner.preferences()).hasSize(1);
    }

    /**
     * The second weight depends on the order of preferences. Rows are written with plain SQL
     * so that the first choice has the larger id: read back in insertion (id) order, it
     * would come second. Only the entity's {@code @OrderBy("priority")} puts it first.
     */
    @Test
    void preferencesReachTheEngineFirstChoiceFirstWhateverTheirInsertionOrder() {
        Long subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        Long studentId = fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");
        jdbc.sql("update time_preference set priority = 2 where student_id = :student")
                .param("student", studentId).update();
        jdbc.sql("""
                insert into time_preference (student_id, priority, day_of_week, start_time,
                        end_time)
                values (:student, 1, 4, cast('17:00' as time), cast('19:00' as time))
                """).param("student", studentId).update();

        assertThat(loader.load(teacherId).learners().getFirst().preferences()).containsExactly(
                new WeekWindow(DayOfWeek.THURSDAY, LocalTime.of(17, 0), LocalTime.of(19, 0)),
                new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(16, 0), LocalTime.of(18, 0)));
    }

    @Test
    void lessonLengthsWithAGapAreRefused() {
        fixtures.standardSetup(teacherId);
        // Sizes 1 and 3: without the check, a pair would get the length meant for three.
        jdbc.sql("update lesson_duration set group_size = 3 where teacher_id = :teacher"
                + " and group_size = 2").param("teacher", teacherId).update();

        assertThatThrownBy(() -> loader.load(teacherId))
                .isInstanceOf(IllegalStateException.class);
    }
}
