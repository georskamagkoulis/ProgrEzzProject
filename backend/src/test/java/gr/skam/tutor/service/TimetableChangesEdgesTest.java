package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.List;

import gr.skam.tutor.dto.ChangeReason;
import gr.skam.tutor.dto.DurationInput;
import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChange;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** The edges of {@link TimetableChangesTest}: answers of seated students, windows, groups. */
@DataJpaTest
@Import(ServiceTestConfig.class)
class TimetableChangesEdgesTest {

    private static final String EMAIL = "timetable-change-edges@example.gr";

    private final ActiveTimetableFixtures timetables;
    private final WeekService weeks;
    private final LessonSetupService lessons;
    private final StudentService students;
    private final TimetableService service;

    TimetableChangesEdgesTest(ActiveTimetableFixtures timetables, WeekService weeks,
            LessonSetupService lessons, StudentService students, TimetableService service) {
        this.timetables = timetables;
        this.weeks = weeks;
        this.lessons = lessons;
        this.students = students;
        this.service = service;
    }

    private List<TimetableChange> changesOf(Active active) {
        return service.active(active.teacherId()).map(Timetable::changes).orElseThrow();
    }

    @Test
    void aSeatedStudentsNewAnswerNamesTheirLesson() {
        Active active = timetables.activate(EMAIL);
        StudentInput anna = students.details(active.teacherId(), active.anna());

        students.update(active.teacherId(), active.anna(), new StudentInput("Άννα Π.",
                anna.email(), anna.grade(), anna.regionId(), anna.enrollments(),
                anna.preferences(), anna.makeup()));

        assertThat(changesOf(active)).containsExactly(new TimetableChange(
                ChangeReason.STUDENTS_CHANGED, List.of(active.lessonOfAnna().id()),
                List.of(active.anna())));
    }

    /** Άννα's lesson, Tuesday 16:00 to 17:00, spans two windows that touch at 16:30. */
    @Test
    void aLessonAcrossTwoTouchingWindowsIsInsideTheWorkingHours() {
        Active active = timetables.activate(EMAIL);

        weeks.replaceWeek(active.teacherId(), new WeekInput(
                List.of(StudentFixtures.window(DayOfWeek.TUESDAY, "16:00", "16:30"),
                        StudentFixtures.window(DayOfWeek.TUESDAY, "16:30", "21:00"),
                        StudentFixtures.window(DayOfWeek.THURSDAY, "17:00", "20:00")),
                List.of(), List.of()));

        assertThat(changesOf(active)).isEmpty();
    }

    @Test
    void aLongerLessonForTwoChangesOnlyThePair() {
        Active active = timetables.activateTwo(EMAIL, GroupPreference.GROUP);
        TimetableLesson pair = active.built().best().lessons().getFirst();

        lessons.replaceDurations(active.teacherId(), new DurationsInput(List.of(
                new DurationInput(1, 60), new DurationInput(2, 120))));

        assertThat(changesOf(active)).containsExactly(new TimetableChange(
                ChangeReason.DURATION_CHANGED, List.of(pair.id()), List.of()));
    }
}
