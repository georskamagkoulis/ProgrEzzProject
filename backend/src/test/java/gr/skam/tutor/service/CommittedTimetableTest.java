package gr.skam.tutor.service;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.Trade;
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
    private final StudentService students;
    private final StudentFixtures fixtures;
    private final TeacherRepository teacherRecords;

    private Long teacherId;

    CommittedTimetableTest(ScheduleService schedules, TimetableService timetables,
            StudentService students, StudentFixtures fixtures,
            TeacherRepository teacherRecords) {
        this.schedules = schedules;
        this.timetables = timetables;
        this.students = students;
        this.fixtures = fixtures;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void createTeacherWithThreeStudents() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        fixtures.standardSetup(teacherId);
        FourChoiceStudents.register(students, teacherId, fixtures.subject(teacherId, "Αρχαία"),
                fixtures.regionId("Γαλάτσι"));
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

    /**
     * An active alternative outlives its build (its link to the build's best is cleared), and
     * is not part of the next build: "one more" differs from the next build's three
     * timetables only, so it is the fourth choice of everyone.
     */
    @Test
    void anActiveAlternativeOfAnEarlierBuildIsNotPartOfTheNextBuild() {
        Alternative chosen = schedules.generate(teacherId).alternatives().getFirst();
        timetables.activate(teacherId, chosen.timetable().id());

        schedules.generate(teacherId);
        Alternative another = schedules.another(teacherId).orElseThrow();

        assertThat(another.pays()).isEqualTo(new Trade(0, 0, 9, 0));
        assertThat(timetables.active(teacherId)).contains(chosen.timetable());
    }
}
