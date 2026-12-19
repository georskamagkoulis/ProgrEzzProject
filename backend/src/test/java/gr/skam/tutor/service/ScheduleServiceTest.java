package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.List;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableGap;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.StudentFixtures.window;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The whole button: readiness check, loading, the real solver, and names on the result.
 * The engine's choices are tested in {@code CpSatSchedulerTest}; here, that the pieces fit.
 *
 * <p>The standard week offers Tuesday 16:00-18:00 and 19:00-21:00, and Thursday
 * 17:00-20:00; lessons last 60 minutes alone.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class ScheduleServiceTest {

    private static final String ANCIENT_GREEK = "Αρχαία";

    private final ScheduleService service;
    private final StudentFixtures fixtures;
    private final LessonSetupService lessons;
    private final StudentService students;
    private final WeekService weeks;

    private Long teacherId;
    private Long subjectId;

    ScheduleServiceTest(ScheduleService service, StudentFixtures fixtures,
            LessonSetupService lessons, StudentService students, WeekService weeks) {
        this.service = service;
        this.fixtures = fixtures;
        this.lessons = lessons;
        this.students = students;
        this.weeks = weeks;
    }

    @BeforeEach
    void setUpTeacher() {
        teacherId = fixtures.teacher("maria@example.gr");
        fixtures.standardSetup(teacherId);
        subjectId = lessons.addSubject(teacherId, new SubjectInput(ANCIENT_GREEK));
    }

    @Test
    void aReadyTeacherGetsATimetableWithNamesAndChoices() {
        // Two lessons a week, on different days: Tuesday (first choice) and Thursday (second).
        Long eleni = students.register(teacherId, new StudentInput("Ελένη", "eleni@example.gr",
                Grade.LYK_B, fixtures.regionId("Γαλάτσι"),
                List.of(new EnrollmentInput(subjectId, 2, GroupPreference.ALONE)),
                List.of(window(DayOfWeek.TUESDAY, "16:00", "18:00"),
                        window(DayOfWeek.THURSDAY, "17:00", "20:00")), List.of()));

        Timetable timetable = service.generate(teacherId).best();

        assertThat(timetable.lessons())
                .extracting(TimetableLesson::day, TimetableLesson::subject,
                        TimetableLesson::host, TimetableLesson::region,
                        TimetableLesson::students)
                .containsExactly(
                        tuple(DayOfWeek.TUESDAY, ANCIENT_GREEK, "Ελένη", "Γαλάτσι",
                                List.of(new TimetableSeat(eleni, "Ελένη", 1))),
                        tuple(DayOfWeek.THURSDAY, ANCIENT_GREEK, "Ελένη", "Γαλάτσι",
                                List.of(new TimetableSeat(eleni, "Ελένη", 2))));
        assertThat(timetable.gaps()).isEmpty();
        assertThat(timetable.provenBest()).isTrue();
    }

    @Test
    void lessonsThatDoNotFitAreListedByName() {
        // Two lessons a week, but the only preference is on Tuesday: one day, one lesson.
        Long nikos = fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");

        Timetable timetable = service.generate(teacherId).best();

        assertThat(timetable.lessons()).extracting(TimetableLesson::day)
                .containsExactly(DayOfWeek.TUESDAY);
        assertThat(timetable.gaps()).containsExactly(
                new TimetableGap(nikos, "Μαθητής nikos@example.gr", ANCIENT_GREEK, 1));
    }

    /**
     * Two lessons a week, one preferred day, and Sunday, a spare hour the student can make: the
     * second lesson is left out rather than placed on Sunday.
     */
    @Test
    void theSpareHoursNeverEnterTheNormalTimetable() {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00")), List.of(),
                List.of(window(DayOfWeek.SUNDAY, "11:00", "13:00"))));
        Long eleni = students.register(teacherId, new StudentInput("Ελένη", "eleni@example.gr",
                Grade.LYK_B, fixtures.regionId("Γαλάτσι"),
                List.of(new EnrollmentInput(subjectId, 2, GroupPreference.ALONE)),
                List.of(window(DayOfWeek.TUESDAY, "16:00", "18:00")),
                List.of(window(DayOfWeek.SUNDAY, "11:00", "13:00"))));

        Timetable timetable = service.generate(teacherId).best();

        assertThat(timetable.lessons()).extracting(TimetableLesson::day)
                .containsExactly(DayOfWeek.TUESDAY);
        assertThat(timetable.gaps()).containsExactly(
                new TimetableGap(eleni, "Ελένη", ANCIENT_GREEK, 1));
    }

    @Test
    void dataThatIsNotReadyGetsNoTimetable() {
        Long newTeacher = fixtures.teacher("new@example.gr");

        assertThatThrownBy(() -> service.generate(newTeacher))
                .isInstanceOf(ScheduleNotReadyException.class);
        assertThatThrownBy(() -> service.generate(-1L))
                .isInstanceOf(ScheduleNotReadyException.class);
    }

    /** The student's only preference is on Tuesday, which the teacher no longer offers. */
    @Test
    void aPreferenceThatNoLongerFitsStopsTheBuild() {
        fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.FRIDAY, "16:00", "20:00")), List.of(), List.of()));

        assertThatThrownBy(() -> service.generate(teacherId))
                .isInstanceOf(ScheduleNotReadyException.class);
    }

    @Test
    void aTeacherWithNoStudentsGetsAnEmptyTimetable() {
        Timetable timetable = service.generate(teacherId).best();

        assertThat(timetable.lessons()).isEmpty();
        assertThat(timetable.gaps()).isEmpty();
    }

    @Test
    void aNullTeacherIsAProgrammingError() {
        assertThatThrownBy(() -> service.generate(null))
                .isInstanceOf(NullPointerException.class);
    }
}
