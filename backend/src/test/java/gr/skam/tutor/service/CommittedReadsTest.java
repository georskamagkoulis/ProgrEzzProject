package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.DurationInput;
import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.PreferenceIssue;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Read-only service methods, each in its own transaction, on committed data.
 *
 * <p>Inside a test transaction the Hibernate session stays open for the whole test, so a lazy
 * association (a student's region or preferences) loads whenever it is touched, even after
 * the service has returned. In the app the session closes when the service's read-only
 * transaction ends ({@code spring.jpa.open-in-view=false}), and touching it later throws
 * {@code LazyInitializationException}. Running outside any test transaction
 * ({@link Propagation#NOT_SUPPORTED}) is what proves each service loads everything it needs
 * before returning.
 *
 * <p>It is also the only place where {@code readOnly = true} really takes effect. Inside a
 * test transaction the service joins the test's read-write transaction and the flag is
 * ignored. Here the service starts its own, and on PostgreSQL (CI) that becomes a
 * {@code READ ONLY} database transaction: if a read-only method ever wrote, PostgreSQL would
 * refuse the write and these tests would fail. H2 does not enforce this.
 *
 * <p>Each test deletes its teacher before and after; the schema's {@code on delete cascade}
 * removes the rest.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedReadsTest {

    private static final String EMAIL = "committed-reads@example.gr";

    private final StudentService students;
    private final ReadinessService readiness;
    private final LessonSetupService lessons;
    private final StudentFixtures fixtures;
    private final TeacherRepository teacherRecords;

    private Long teacherId;
    private Long studentId;

    CommittedReadsTest(StudentService students, ReadinessService readiness,
            LessonSetupService lessons, StudentFixtures fixtures,
            TeacherRepository teacherRecords) {
        this.students = students;
        this.readiness = readiness;
        this.lessons = lessons;
        this.fixtures = fixtures;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void createStudent() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        Long subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        // In Γαλάτσι, the standard school's region: no travel time is needed to be ready.
        studentId = fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    @Test
    void theListLoadsEachStudentsRegionBeforeItsTransactionEnds() {
        assertThat(students.list(teacherId)).containsExactly(new StudentSummary(studentId,
                "Μαθητής nikos@example.gr", Grade.LYK_C, "Γαλάτσι", false, false,
                ServiceTestConfig.NOW, false, false));
    }

    @Test
    void theReadinessReportLoadsPreferencesBeforeItsTransactionEnds() {
        // With three-hour lessons the student's two-hour preference is too short; to name
        // it, the report must read the student's preferences.
        lessons.replaceDurations(teacherId, new DurationsInput(List.of(
                new DurationInput(1, 180))));

        assertThat(readiness.check(teacherId).preferences()).containsExactly(
                new PreferenceIssue(studentId, "Μαθητής nikos@example.gr", 1,
                        new WeeklyInterval(DayOfWeek.TUESDAY, LocalTime.of(16, 0),
                                LocalTime.of(18, 0)),
                        ProblemCode.SHORTER_THAN_LESSON));
    }

    @Test
    void aCompleteSetupIsReadyAfterEveryStepCommitted() {
        assertThat(readiness.check(teacherId).isReady()).isTrue();
    }

    /**
     * GDPR erasure through JPA, the way the app will do it: Hibernate deletes only the
     * teacher row, in its own committed transaction, and the schema's cascades remove the
     * students with their subjects, enrollments and preferences. The cascade itself is
     * checked row by row in {@code SchemaConstraintsTest}; this test shows the services see
     * the teacher's data gone afterwards.
     */
    @Test
    void deletingTheTeacherThroughJpaLeavesNothingForTheServices() {
        teacherRecords.deleteById(teacherId);

        assertThat(students.list(teacherId)).isEmpty();
        assertThat(readiness.check(teacherId).weekMissing()).isTrue();
    }
}
