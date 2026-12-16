package gr.skam.tutor.service;

import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.Timetable;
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
 * Drafts and the active timetable on committed data, outside any test transaction.
 *
 * <p>Shows that the package-private beans get their transactions through Spring's proxies:
 * without one, the drafts' bulk delete would fail with {@code TransactionRequiredException},
 * and reading a saved timetable's lazy lessons with {@code LazyInitializationException}.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedTimetableTest {

    private static final String EMAIL = "committed-timetable@example.gr";

    private final ScheduleService schedules;
    private final TimetableService timetables;
    private final LessonSetupService lessons;
    private final StudentFixtures fixtures;
    private final TeacherRepository teacherRecords;

    private Long teacherId;

    CommittedTimetableTest(ScheduleService schedules, TimetableService timetables,
            LessonSetupService lessons, StudentFixtures fixtures,
            TeacherRepository teacherRecords) {
        this.schedules = schedules;
        this.timetables = timetables;
        this.lessons = lessons;
        this.fixtures = fixtures;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void createTeacherWithAStudent() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        Long subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    @Test
    void theActiveTimetableOutlivesLaterBuilds() {
        Timetable chosen = schedules.generate(teacherId).best();
        timetables.activate(teacherId, chosen.id());

        Timetable later = schedules.generate(teacherId).best();

        assertThat(later.id()).isNotEqualTo(chosen.id());
        assertThat(timetables.active(teacherId)).contains(chosen);
    }
}
