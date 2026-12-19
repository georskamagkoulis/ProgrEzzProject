package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.List;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.repository.TeacherRepository;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static gr.skam.tutor.service.StudentFixtures.window;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Erasing a student of a group lesson in the active timetable (GDPR), on committed data, so
 * that the database's cascade really runs. The other student loses the lesson or a partner
 * without being told by the data itself: the timetable says it needs building again.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedRebuildTest {

    private static final String EMAIL = "committed-rebuild@example.gr";

    private final ScheduleService schedules;
    private final TimetableService timetables;
    private final StudentService students;
    private final StudentFixtures fixtures;
    private final TeacherRepository teacherRecords;

    private Long teacherId;
    private TimetableLesson pair;

    CommittedRebuildTest(ScheduleService schedules, TimetableService timetables,
            StudentService students, StudentFixtures fixtures,
            TeacherRepository teacherRecords) {
        this.schedules = schedules;
        this.timetables = timetables;
        this.students = students;
        this.fixtures = fixtures;
        this.teacherRecords = teacherRecords;
    }

    /** Two students who both want a group lesson of the same subject: one pair lesson. */
    @BeforeEach
    void activateATimetableWithAPair() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        fixtures.standardSetup(teacherId);
        Long subjectId = fixtures.subject(teacherId, "Αρχαία");
        registerWantingAGroup(subjectId, "anna@example.gr");
        registerWantingAGroup(subjectId, "nikos@example.gr");
        Timetable built = schedules.generate(teacherId).best();
        timetables.activate(teacherId, built.id());
        assertThat(built.lessons()).hasSize(1);
        pair = built.lessons().getFirst();
        assertThat(pair.students()).hasSize(2);
        assertThat(built.needsRebuild()).isFalse();
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    private void registerWantingAGroup(Long subjectId, String email) {
        students.register(teacherId, new StudentInput("Μαθητής " + email, email, Grade.LYK_C,
                fixtures.regionId("Γαλάτσι"),
                List.of(new EnrollmentInput(subjectId, 1, GroupPreference.GROUP)),
                List.of(window(DayOfWeek.TUESDAY, "16:00", "18:00")), List.of()));
    }

    private Long hostId() {
        return pair.students().stream()
                .filter(seat -> seat.fullName().equals(pair.host()))
                .findFirst()
                .orElseThrow()
                .studentId();
    }

    private Long guestId() {
        Long host = hostId();
        return pair.students().stream()
                .map(TimetableSeat::studentId)
                .filter(id -> !id.equals(host))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void erasingTheHostTakesTheWholeLessonAndAsksForARebuild() {
        students.delete(teacherId, hostId());

        Timetable active = timetables.active(teacherId).orElseThrow();
        assertThat(active.lessons()).isEmpty();
        assertThat(active.needsRebuild()).isTrue();
    }

    @Test
    void erasingTheGuestLeavesTheHostAloneAndAsksForARebuild() {
        students.delete(teacherId, guestId());

        Timetable active = timetables.active(teacherId).orElseThrow();
        assertThat(active.lessons()).singleElement()
                .extracting(TimetableLesson::students)
                .asInstanceOf(InstanceOfAssertFactories.LIST)
                .hasSize(1);
        assertThat(active.needsRebuild()).isTrue();
    }
}
