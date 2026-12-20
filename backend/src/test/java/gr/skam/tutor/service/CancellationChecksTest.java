package gr.skam.tutor.service;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ActiveTimetableFixtures.withMakeUp;
import static gr.skam.tutor.service.ActiveTimetableFixtures.withoutMakeUp;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the rearrangement service refuses, and why. The clock stands on Monday 7 September
 * 2026, 11:00 in Athens.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class CancellationChecksTest {

    private static final LocalDate THIS_WEEK = LocalDate.of(2026, 9, 7);

    private final RearrangementService rearrangements;
    private final LaterRearrangements later;
    private final ActiveTimetableFixtures timetables;
    private final StudentFixtures fixtures;

    private Active active;

    CancellationChecksTest(RearrangementService rearrangements, LaterRearrangements later,
            ActiveTimetableFixtures timetables, StudentFixtures fixtures) {
        this.rearrangements = rearrangements;
        this.later = later;
        this.timetables = timetables;
        this.fixtures = fixtures;
    }

    @BeforeEach
    void activateATimetable() {
        active = timetables.activate("cancellation-checks@example.gr");
    }

    private static CancellationsInput week(LocalDate weekStart, CancellationInput... entries) {
        return new CancellationsInput(weekStart, Arrays.asList(entries));
    }

    private List<DataProblem> problemsOf(CancellationsInput input) {
        return problemsOf(rearrangements, input);
    }

    private List<DataProblem> problemsOf(RearrangementService service,
            CancellationsInput input) {
        return ServiceTestConfig.problemsOf(() -> service.rearrange(active.teacherId(), input));
    }

    @Test
    void aMissingWeekAndListAreReportedTogether() {
        assertThat(problemsOf(new CancellationsInput(null, null))).containsExactly(
                new DataProblem("cancellations", ProblemCode.REQUIRED),
                new DataProblem("weekStart", ProblemCode.REQUIRED));
    }

    @Test
    void missingPartsOfTheEntriesAreReported() {
        assertThat(problemsOf(week(THIS_WEEK, null, new CancellationInput(null, null))))
                .containsExactly(
                        new DataProblem("cancellations[0]", ProblemCode.REQUIRED),
                        new DataProblem("cancellations[1].lessonId", ProblemCode.REQUIRED),
                        new DataProblem("cancellations[1].makeUp", ProblemCode.REQUIRED));
    }

    @Test
    void aWeekStartsOnAMondayAndALessonIsCancelledOnce() {
        assertThat(problemsOf(week(THIS_WEEK.plusDays(1), withMakeUp(active.lessonOfAnna()),
                withoutMakeUp(active.lessonOfAnna())))).containsExactly(
                        new DataProblem("weekStart", ProblemCode.INVALID),
                        new DataProblem("cancellations[1]", ProblemCode.DUPLICATE));
    }

    @Test
    void threeCancellationsAreTooMany() {
        assertThat(problemsOf(week(THIS_WEEK, withMakeUp(active.lessonOfAnna()),
                withMakeUp(active.lessonOfNikos()), withMakeUp(active.lessonOfEleni()))))
                .containsExactly(new DataProblem("cancellations", ProblemCode.TOO_LONG));
    }

    /** At Tuesday 16:00 sharp Άννα's lesson has begun; that of Νίκος, at 17:00, has not. */
    @Test
    void aLessonThatHasBegunCannotBeCancelled() {
        RearrangementService atFour = later.at(Tuesday.at(16, 0));

        assertThat(problemsOf(atFour, week(THIS_WEEK, withoutMakeUp(active.lessonOfNikos()),
                withoutMakeUp(active.lessonOfAnna())))).containsExactly(
                        new DataProblem("cancellations[1]", ProblemCode.ALREADY_BEGUN));
        assertThat(atFour.rearrange(active.teacherId(),
                week(THIS_WEEK, withoutMakeUp(active.lessonOfNikos()))).lessons())
                .containsExactly(active.lessonOfAnna(), active.lessonOfEleni());
    }

    @Test
    void everyLessonOfAPastWeekHasBegun() {
        assertThat(problemsOf(week(THIS_WEEK.minusWeeks(1), withMakeUp(active.lessonOfEleni()))))
                .containsExactly(new DataProblem("cancellations[0]", ProblemCode.ALREADY_BEGUN));
    }

    @Test
    void aLessonOfADraftIsNotFound() {
        CancellationsInput input = week(THIS_WEEK, withMakeUp(active.draftLessonOfAnna()));

        assertThatThrownBy(() -> rearrangements.rearrange(active.teacherId(), input))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("active lesson");
    }

    @Test
    void aLessonOfAnotherTeacherIsNotFound() {
        Active other = timetables.activate("cancellation-checks-other@example.gr");
        CancellationsInput input = week(THIS_WEEK, withMakeUp(active.lessonOfAnna()));

        assertThatThrownBy(() -> rearrangements.rearrange(other.teacherId(), input))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("active lesson");
    }

    @Test
    void aTeacherWithoutAnActiveTimetableIsRefused() {
        Long teacherId = fixtures.teacher("cancellation-checks-new@example.gr");
        CancellationsInput input = week(THIS_WEEK, withMakeUp(active.lessonOfAnna()));

        assertThatThrownBy(() -> rearrangements.rearrange(teacherId, input))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("active timetable");
    }

    /** A new student from a region without travel times is in no lesson of the week. */
    @Test
    void aNewStudentWithGapsInTheirDataDoesNotStopACancellation() {
        fixtures.studentTaking(active.teacherId(), active.subjectId(), "new@example.gr",
                "Νέο Ηράκλειο");

        assertThat(rearrangements.rearrange(active.teacherId(),
                week(THIS_WEEK, withoutMakeUp(active.lessonOfAnna()))).lessons())
                .containsExactly(active.lessonOfNikos(), active.lessonOfEleni());
    }

    /**
     * Without Tuesdays every student has preferences that no longer fit. Ελένη's lesson of
     * Thursday could be made up only on a Tuesday: it finds no time, but is not refused.
     */
    @Test
    void preferencesThatNoLongerFitDoNotStopACancellation() {
        timetables.stopTuesdays(active.teacherId());

        RearrangedWeek rearranged = rearrangements.rearrange(active.teacherId(),
                week(THIS_WEEK, withoutMakeUp(active.lessonOfAnna()),
                        withMakeUp(active.lessonOfEleni())));

        assertThat(rearranged.lessons()).containsExactly(active.lessonOfNikos());
        assertThat(rearranged.noMakeUp()).containsExactly(active.lessonOfEleni());
    }

    /** The tutoring school now takes the hour of Ελένη's lesson: even the week as is breaks. */
    @Test
    void aWeekThatBreaksTheRulesAsItStandsHasNoAnswer() {
        timetables.moveTheSchoolOntoThursdayAtSeven(active.teacherId());
        CancellationsInput input = week(THIS_WEEK, withoutMakeUp(active.lessonOfAnna()));

        assertThatThrownBy(() -> rearrangements.rearrange(active.teacherId(), input))
                .isInstanceOf(NoScheduleFoundException.class);
    }

    @Test
    void aMissingTravelTimeOfTheWeekIsRefused() {
        timetables.moveTheSchoolFarAway(active.teacherId());
        CancellationsInput input = week(THIS_WEEK, withoutMakeUp(active.lessonOfAnna()));

        assertThatThrownBy(() -> rearrangements.rearrange(active.teacherId(), input))
                .isInstanceOf(ScheduleNotReadyException.class);
    }
}
