package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.ChangeReason;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChange;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The gentle sign that today's data differs from the data of the active timetable (stage 5
 * decision 2): one test per reason, found by comparing, so an undone change shows nothing.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class TimetableChangesTest {

    private static final String EMAIL = "timetable-changes@example.gr";

    private final ActiveTimetableFixtures timetables;
    private final StudentFixtures fixtures;
    private final AdjustmentFixtures adjustments;
    private final TimetableService service;

    TimetableChangesTest(ActiveTimetableFixtures timetables, StudentFixtures fixtures,
            AdjustmentFixtures adjustments, TimetableService service) {
        this.timetables = timetables;
        this.fixtures = fixtures;
        this.adjustments = adjustments;
        this.service = service;
    }

    private List<TimetableChange> changesOf(Active active) {
        return service.active(active.teacherId()).map(Timetable::changes).orElseThrow();
    }

    private static TimetableChange lessons(ChangeReason reason, TimetableLesson... lessons) {
        return new TimetableChange(reason,
                List.of(lessons).stream().map(TimetableLesson::id).toList(), List.of());
    }

    @Test
    void aTimetableJustBuiltHasNoChanges() {
        // The school, Tuesday 18:00 to 19:00, starts as Νίκος's lesson ends: no overlap.
        assertThat(changesOf(timetables.activate(EMAIL))).isEmpty();
    }

    @Test
    void aNewStudentIsAChangeOfTheStudentsInNoLesson() {
        Active active = timetables.activate(EMAIL);

        Long stavros = fixtures.studentTaking(active.teacherId(), active.subjectId(),
                "stavros@example.gr");

        assertThat(changesOf(active)).containsExactly(
                new TimetableChange(ChangeReason.STUDENTS_CHANGED, List.of(), List.of(stavros)));
    }

    @Test
    void aShorterLessonAloneChangesTheLengthOfEveryLessonAlone() {
        Active active = timetables.activate(EMAIL);

        adjustments.shortenLessonsAlone(active.teacherId());

        assertThat(changesOf(active)).containsExactly(lessons(ChangeReason.DURATION_CHANGED,
                active.lessonOfAnna(), active.lessonOfNikos(), active.lessonOfEleni()));
    }

    @Test
    void droppingADayLeavesItsLessonsOutsideTheWorkingHours() {
        Active active = timetables.activate(EMAIL);

        timetables.stopTuesdays(active.teacherId());

        assertThat(changesOf(active)).containsExactly(lessons(ChangeReason.OUTSIDE_WORK_HOURS,
                active.lessonOfAnna(), active.lessonOfNikos()));
    }

    @Test
    void theSchoolMovedOntoALessonNamesThatLesson() {
        Active active = timetables.activate(EMAIL);

        timetables.moveTheSchoolOntoThursdayAtSeven(active.teacherId());

        assertThat(changesOf(active)).containsExactly(
                lessons(ChangeReason.SCHOOL_OVER_LESSON, active.lessonOfEleni()));
    }

    @Test
    void spareHoursTakenAwayLeaveTheStudentsMakeupHoursOut() {
        Active active = timetables.activateOneWithSpareHours(EMAIL);

        // The same working hours, with no spare hours left (and no school, which shows nothing).
        fixtures.leaveTheSchool(active.teacherId());

        assertThat(changesOf(active)).containsExactly(new TimetableChange(
                ChangeReason.MAKEUP_HOURS_CHANGED, List.of(), List.of(active.anna())));
    }

    @Test
    void aChangeUndoneNoLongerShows() {
        Active active = timetables.activate(EMAIL);
        timetables.stopTuesdays(active.teacherId());

        fixtures.standardSetup(active.teacherId());

        assertThat(changesOf(active)).isEmpty();
    }
}
