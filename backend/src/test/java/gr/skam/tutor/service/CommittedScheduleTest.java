package gr.skam.tutor.service;

import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableLesson;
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
 * The button on committed data, outside any test transaction, which would otherwise hide
 * whether the service's own proxy opens one around the solver.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedScheduleTest {

    private static final String EMAIL = "committed-schedule@example.gr";

    private final ScheduleService service;
    private final TransactionWatchingScheduler scheduler;
    private final LessonSetupService lessons;
    private final StudentFixtures fixtures;
    private final TeacherRepository teacherRecords;

    private Long teacherId;

    CommittedScheduleTest(ScheduleService service, TransactionWatchingScheduler scheduler,
            LessonSetupService lessons, StudentFixtures fixtures,
            TeacherRepository teacherRecords) {
        this.service = service;
        this.scheduler = scheduler;
        this.lessons = lessons;
        this.fixtures = fixtures;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void createTeacher() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        fixtures.standardSetup(teacherId);
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    /**
     * The point of the service's design: the reading transaction is closed, and its database
     * connection returned to the pool, before the solver starts. The reading itself, lazy
     * lists included, works on committed data.
     */
    @Test
    void theSolverRunsWithNoTransactionOpen() {
        Long subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");
        scheduler.forget();

        Timetable timetable = service.generate(teacherId).best();

        assertThat(scheduler.sawTransaction()).isFalse();
        assertThat(timetable.lessons()).extracting(TimetableLesson::host)
                .containsExactly("Μαθητής nikos@example.gr");
    }

    /** The same for "one more": no connection held while the engine runs. */
    @Test
    void oneMoreSolvesWithNoTransactionOpen() {
        Long subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");
        service.generate(teacherId);
        scheduler.forget();

        service.another(teacherId);

        assertThat(scheduler.sawTransaction()).isFalse();
    }
}
