package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.LessonChange;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.TeachingWeek;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.WeekChangedException;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static gr.skam.tutor.service.ActiveTimetableFixtures.withMakeUp;
import static gr.skam.tutor.service.ActiveTimetableFixtures.withoutMakeUp;
import static gr.skam.tutor.service.SeenWeeks.seen;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Weeks confirmed with real commits, outside any test transaction, each step as one request.
 * The clock stands on Monday 7 September 2026, 11:00 in Athens.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedWeekChangesTest {

    private static final String EMAIL = "committed-week-changes@example.gr";
    private static final LocalDate THIS_WEEK = LocalDate.of(2026, 9, 7);
    private static final LocalTime FIVE = LocalTime.of(17, 0);
    private static final LocalTime SIX = LocalTime.of(18, 0);

    private final RearrangementService rearrangements;
    private final TeachingWeekService weeks;
    private final TimetableService timetables;
    private final ActiveTimetableFixtures fixtures;
    private final AdjustmentFixtures adjustments;

    private Active active;

    CommittedWeekChangesTest(RearrangementService rearrangements, TeachingWeekService weeks,
            TimetableService timetables, ActiveTimetableFixtures fixtures,
            AdjustmentFixtures adjustments) {
        this.rearrangements = rearrangements;
        this.weeks = weeks;
        this.timetables = timetables;
        this.fixtures = fixtures;
        this.adjustments = adjustments;
    }

    @BeforeEach
    void activateATimetable() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        active = fixtures.activate(EMAIL);
    }

    @AfterEach
    void deleteTeacher() {
        adjustments.deleteTeacher(EMAIL);
    }

    private static CancellationsInput cancel(CancellationInput... cancellations) {
        return new CancellationsInput(THIS_WEEK, List.of(cancellations));
    }

    /** Looks at the proposal and confirms it, as the teacher does. */
    private void confirm(CancellationInput... cancellations) {
        CancellationsInput input = cancel(cancellations);
        rearrangements.confirm(active.teacherId(), input,
                seen(rearrangements.rearrange(active.teacherId(), input)));
    }

    private TeachingWeek thisWeek() {
        return weeks.week(active.teacherId(), THIS_WEEK);
    }

    private TeachingWeek asUsual(LocalDate weekStart) {
        return new TeachingWeek(weekStart, active.built().best().lessons(), List.of(), List.of(),
                List.of(), 2, List.of(), false);
    }

    /** Άννα's lesson of Tuesday 16:00 goes to Thursday 17:00, her third choice. */
    @Test
    void aConfirmedWeekIsSavedForThatWeekOnly() {
        TimetableLesson usual = active.lessonOfAnna();

        confirm(withMakeUp(usual));

        TimetableLesson madeUp = new TimetableLesson(usual.id(), DayOfWeek.THURSDAY, FIVE, SIX,
                "Αρχαία", "Άννα", "Γαλάτσι",
                List.of(new TimetableSeat(active.anna(), "Άννα", 3)));
        assertThat(thisWeek()).isEqualTo(new TeachingWeek(THIS_WEEK,
                List.of(active.lessonOfNikos(), madeUp, active.lessonOfEleni()),
                List.of(new LessonChange(usual, DayOfWeek.THURSDAY, FIVE, SIX)),
                List.of(), List.of(), 1, List.of(), true));
        assertThat(weeks.week(active.teacherId(), THIS_WEEK.plusWeeks(1)))
                .isEqualTo(asUsual(THIS_WEEK.plusWeeks(1)));
        assertThat(timetables.active(active.teacherId())).contains(active.built().best());
    }

    @Test
    void aSecondCancellationStartsFromTheChangedWeekAndAThirdIsRefused() {
        confirm(withMakeUp(active.lessonOfAnna()));

        confirm(withoutMakeUp(active.lessonOfNikos()));

        TeachingWeek week = thisWeek();
        assertThat(week.lessons()).extracting(TimetableLesson::id).containsExactly(
                active.lessonOfAnna().id(), active.lessonOfEleni().id());
        assertThat(week.makeUps()).hasSize(1);
        assertThat(week.notHeld()).containsExactly(active.lessonOfNikos());
        assertThat(week.cancellationsLeft()).isZero();
        assertThat(ServiceTestConfig.problemsOf(() -> rearrangements.rearrange(
                active.teacherId(), cancel(withoutMakeUp(active.lessonOfEleni())))))
                .containsExactly(new DataProblem("cancellations", ProblemCode.TOO_LONG));
    }

    /**
     * Her lesson, made up on Thursday, is cancelled again. Tuesday 16:00, her first choice, is
     * free, but Tuesday is the day she could not come: no time is left.
     */
    @Test
    void aLessonCancelledAgainDoesNotReturnToTheDayItMissed() {
        confirm(withMakeUp(active.lessonOfAnna()));

        confirm(withMakeUp(active.lessonOfAnna()));

        assertThat(thisWeek().makeUps()).isEmpty();
        assertThat(thisWeek().notHeld()).containsExactly(active.lessonOfAnna());
        assertThat(thisWeek().cancellationsLeft()).isZero();
    }

    @Test
    void aLessonThatIsNotHeldCannotBeCancelledAgain() {
        confirm(withoutMakeUp(active.lessonOfAnna()));

        assertThat(ServiceTestConfig.problemsOf(() -> rearrangements.rearrange(
                active.teacherId(), cancel(withoutMakeUp(active.lessonOfAnna())))))
                .containsExactly(
                        new DataProblem("cancellations[0]", ProblemCode.ALREADY_CANCELLED));
    }

    /** With a make-up, without one, and with two cancellations: never "too many" or alike. */
    @Test
    void aDoublePressSavesOnceAndSaysThatTheWeekChanged() {
        for (CancellationsInput input : List.of(cancel(withMakeUp(active.lessonOfAnna())),
                cancel(withoutMakeUp(active.lessonOfAnna())),
                cancel(withMakeUp(active.lessonOfAnna()),
                        withoutMakeUp(active.lessonOfNikos())))) {
            RearrangedWeek proposal = rearrangements.rearrange(active.teacherId(), input);
            rearrangements.confirm(active.teacherId(), input, seen(proposal));
            TeachingWeek saved = thisWeek();

            assertThatThrownBy(() -> rearrangements.confirm(active.teacherId(), input,
                    seen(proposal))).isInstanceOf(WeekChangedException.class);

            assertThat(thisWeek()).isEqualTo(saved);
            weeks.undo(active.teacherId(), THIS_WEEK);
        }
    }

    /**
     * Two open screens: one proposes to drop Άννα's lesson, the other confirms it made up on
     * Thursday. The first leads to the same times as before, but would take the make-up back.
     */
    @Test
    void aProposalFromAnEarlierWeekIsNotSaved() {
        CancellationsInput drop = cancel(withoutMakeUp(active.lessonOfAnna()));
        RearrangedWeek old = rearrangements.rearrange(active.teacherId(), drop);
        confirm(withMakeUp(active.lessonOfAnna()));

        assertThatThrownBy(() -> rearrangements.confirm(active.teacherId(), drop, seen(old)))
                .isInstanceOf(WeekChangedException.class);

        assertThat(thisWeek().makeUps()).hasSize(1);
    }

    /** After the proposal Thursday 17:00 is forbidden to Άννα: the week would be another. */
    @Test
    void aProposalThatNoLongerHoldsIsNotSaved() {
        CancellationsInput input = cancel(withMakeUp(active.lessonOfAnna()));
        RearrangedWeek proposal = rearrangements.rearrange(active.teacherId(), input);
        adjustments.forbid(active.teacherId(), active.anna(), active.subjectId(),
                new WeeklyInterval(DayOfWeek.THURSDAY, FIVE, SIX));

        assertThatThrownBy(() -> rearrangements.confirm(active.teacherId(), input,
                seen(proposal))).isInstanceOf(WeekChangedException.class);

        assertThat(thisWeek()).isEqualTo(asUsual(THIS_WEEK));
    }

    @Test
    void undoingReturnsTheWholeWeekToTheTimetable() {
        confirm(withMakeUp(active.lessonOfAnna()));
        confirm(withoutMakeUp(active.lessonOfNikos()));

        weeks.undo(active.teacherId(), THIS_WEEK);

        assertThat(thisWeek()).isEqualTo(asUsual(THIS_WEEK));
    }

    @Test
    void theChangesGoWithTheTimetableAndDoNotComeBack() {
        confirm(withoutMakeUp(active.lessonOfAnna()));
        Long best = active.built().best().id();

        timetables.activate(active.teacherId(), best);
        assertThat(thisWeek().notHeld()).hasSize(1);

        timetables.activate(active.teacherId(),
                active.built().alternatives().getFirst().timetable().id());
        assertThat(thisWeek().notHeld()).isEmpty();

        timetables.activate(active.teacherId(), best);
        assertThat(thisWeek()).isEqualTo(asUsual(THIS_WEEK));
    }

    /**
     * Two students alone on Tuesday, 16:00 and 17:00, the school at 18:00. Without the second,
     * the first moves to 17:00, as liked as before, and the teacher does not wait an hour.
     */
    @Test
    void aLessonThatMovesForAnotherIsSavedAsAMoveNotACancellation() {
        deleteTeacher();
        active = fixtures.activateTwo(EMAIL, GroupPreference.ALONE);
        TimetableLesson atFour = active.built().best().lessons().get(0);
        TimetableLesson atFive = active.built().best().lessons().get(1);

        confirm(withoutMakeUp(atFive));

        assertThat(thisWeek().moves()).containsExactly(
                new LessonChange(atFour, DayOfWeek.TUESDAY, FIVE, SIX));
        assertThat(thisWeek().makeUps()).isEmpty();
        assertThat(thisWeek().notHeld()).containsExactly(atFive);
        assertThat(thisWeek().cancellationsLeft()).isOne();
    }

    /** Both prefer Thursday next: the lesson of 90 minutes goes there with both of them. */
    @Test
    void aGroupLessonIsMadeUpWithTheWholeGroup() {
        deleteTeacher();
        active = fixtures.activateTwo(EMAIL, GroupPreference.GROUP);
        TimetableLesson group = active.built().best().lessons().getFirst();

        confirm(withMakeUp(group));

        TimetableLesson madeUp = thisWeek().lessons().getFirst();
        assertThat(thisWeek().lessons()).hasSize(1);
        assertThat(madeUp.id()).isEqualTo(group.id());
        assertThat(madeUp.day()).isEqualTo(DayOfWeek.THURSDAY);
        assertThat(madeUp.end()).isEqualTo(madeUp.start().plusMinutes(90));
        assertThat(madeUp.students()).extracting(TimetableSeat::studentId)
                .containsExactlyElementsOf(active.studentIds());
        assertThat(madeUp.students()).extracting(TimetableSeat::preferenceRank)
                .containsExactly(2, 2);
    }
}
