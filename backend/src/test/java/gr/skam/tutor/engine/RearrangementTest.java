package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Weeks rearranged after cancellations, worked out on paper. Unless a test says otherwise,
 * the teacher offers Tuesday and Wednesday 15:00-21:00, every student lives in Galatsi and has
 * one lesson of Ancient Greek a week alone, a lesson lasts an hour, and the week has not
 * begun.
 */
class RearrangementTest {

    private static final long ANCIENT_GREEK = 10L;
    private static final long GALATSI = 1L;
    private static final long KYPSELI = 2L;
    private static final List<Integer> LESSON_MINUTES = List.of(60, 90);
    private static final List<WeekWindow> OFFERED = List.of(tue(15, 21), wed(15, 21));
    private static final TravelMatrix NO_TRAVEL = new TravelMatrix(List.of());
    private static final TravelMatrix HALF_AN_HOUR_TO_KYPSELI = new TravelMatrix(
            List.of(new RegionTrip(GALATSI, KYPSELI, 30)));

    private final Rearranger rearranger = new CpSatRearranger();

    private static WeekWindow tue(int startHour, int endHour) {
        return tue(startHour, 0, endHour, 0);
    }

    private static WeekWindow tue(int startHour, int startMinute, int endHour, int endMinute) {
        return new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(startHour, startMinute),
                LocalTime.of(endHour, endMinute));
    }

    private static WeekWindow wed(int startHour, int endHour) {
        return wed(startHour, 0, endHour, 0);
    }

    private static WeekWindow wed(int startHour, int startMinute, int endHour, int endMinute) {
        return new WeekWindow(DayOfWeek.WEDNESDAY, LocalTime.of(startHour, startMinute),
                LocalTime.of(endHour, endMinute));
    }

    /** A student who lives in the region, with the choices in order of preference. */
    private static Learner student(long id, long regionId, WeekWindow... choices) {
        return new Learner(id, "LYK_A", false, regionId,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)), List.of(choices));
    }

    private static Learner student(long id, WeekWindow... choices) {
        return student(id, GALATSI, choices);
    }

    /** The lesson of a student alone at home, at the given rank of the student's choices. */
    private static PlacedLesson lessonOf(long learnerId, long regionId, WeekWindow time,
            int rank) {
        return new PlacedLesson(ANCIENT_GREEK, time, learnerId, regionId,
                List.of(new Seat(learnerId, rank)));
    }

    /** The lesson of a student alone in Galatsi, at the first choice. */
    private static PlacedLesson lessonOf(long learnerId, WeekWindow time) {
        return lessonOf(learnerId, GALATSI, time, 1);
    }

    private static ScheduleProblem week(Learner... learners) {
        return new ScheduleProblem(OFFERED, LESSON_MINUTES, List.of(learners), NO_TRAVEL);
    }

    private static WeekChange change(ScheduleProblem week, List<PlacedLesson> timetable,
            Cancellation... cancellations) {
        return new WeekChange(week, timetable, List.of(cancellations), MakeupHours.NONE,
                Optional.empty());
    }

    private static WeekChange changeAt(WeekMoment now, ScheduleProblem week,
            List<PlacedLesson> timetable, Cancellation... cancellations) {
        return new WeekChange(week, timetable, List.of(cancellations), MakeupHours.NONE,
                Optional.of(now));
    }

    private static Cancellation withMakeUp(PlacedLesson lesson) {
        return new Cancellation(lesson, true);
    }

    private static Cancellation withoutMakeUp(PlacedLesson lesson) {
        return new Cancellation(lesson, false);
    }

    private static WeekMoment tuesdayAt(int hour, int minute) {
        return new WeekMoment(DayOfWeek.TUESDAY, LocalTime.of(hour, minute));
    }

    /** Made up on Wednesday and cancelled again: Tuesday is free, but she missed it already. */
    @Test
    void aLessonCancelledAgainAvoidsTheDaysItMissed() {
        PlacedLesson madeUp = lessonOf(1, GALATSI, wed(16, 17), 2);
        ScheduleProblem week = week(student(1, tue(16, 17), wed(16, 17)));

        Rearrangement again = rearranger.rearrange(change(week, List.of(madeUp),
                new Cancellation(madeUp, true, Set.of(DayOfWeek.TUESDAY))));
        Rearrangement first = rearranger.rearrange(change(week, List.of(madeUp),
                withMakeUp(madeUp)));

        assertThat(again.noMakeUp()).containsExactly(madeUp);
        assertThat(first.makeUps()).containsExactly(new LessonMove(madeUp, tue(16, 17)));
    }

    /**
     * 16, 17 and 18 on Tuesday; 17 goes without a make-up and leaves an hour's wait. Student 3
     * likes 17:00 best, so the lesson at 18:00 moves up and the wait is gone.
     */
    @Test
    void aGapLeftByACancellationIsClosed() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson last = lessonOf(3, GALATSI, tue(18, 19), 2);

        Rearrangement week = rearranger.rearrange(change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18)), student(3, tue(17, 18), tue(18, 19))),
                List.of(first, cancelled, last), withoutMakeUp(cancelled)));

        assertThat(week.moves()).containsExactly(new LessonMove(last, tue(17, 18)));
        assertThat(week.makeUps()).isEmpty();
        assertThat(week.lessons()).containsExactly(first, lessonOf(3, tue(17, 18)));
        assertThat(week.score()).isEqualTo(new WeekScore(0, 0, 1, 0));
        assertThat(week.provenBest()).isTrue();
    }

    /** As above, but student 3 likes 18:00 best: nobody moves to a time liked less. */
    @Test
    void aLessonNeverMovesToATimeLikedLess() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson last = lessonOf(3, tue(18, 19));

        Rearrangement week = rearranger.rearrange(change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18)), student(3, tue(18, 19), tue(17, 18))),
                List.of(first, cancelled, last), withoutMakeUp(cancelled)));

        assertThat(week.moves()).isEmpty();
        assertThat(week.score()).isEqualTo(new WeekScore(0, 60, 0, 0));
    }

    /**
     * As in the first test, but the timetable still says 18:00 was student 3's first choice:
     * the student has since put 17:00 first. Today's preferences count, so the lesson moves.
     */
    @Test
    void todaysPreferencesCountNotTheRanksOfTheBuild() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson last = lessonOf(3, tue(18, 19));

        Rearrangement week = rearranger.rearrange(change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18)), student(3, tue(17, 18), tue(18, 19))),
                List.of(first, cancelled, last), withoutMakeUp(cancelled)));

        assertThat(week.moves()).containsExactly(new LessonMove(last, tue(17, 18)));
    }

    /** The last lesson of the day goes: the free time after 18:00 is not lost, nobody moves. */
    @Test
    void aGapAtTheEndOfTheDayIsNotLost() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson second = lessonOf(2, tue(17, 18));
        PlacedLesson cancelled = lessonOf(3, tue(18, 19));

        Rearrangement week = rearranger.rearrange(change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18)), student(3, tue(18, 19))),
                List.of(first, second, cancelled), withoutMakeUp(cancelled)));

        assertThat(week.moves()).isEmpty();
        assertThat(week.lessons()).containsExactly(first, second);
        assertThat(week.score()).isEqualTo(new WeekScore(0, 0, 0, 0));
    }

    /**
     * Tuesday's 17:00 goes. On Wednesday there is an hour's wait between 16:00 and 18:00, and
     * student 4 likes 17:00 best; but the cancellation does not touch Wednesday, so it stays.
     */
    @Test
    void theDaysACancellationDoesNotTouchStayAsTheyAre() {
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson wednesdayFirst = lessonOf(3, wed(16, 17));
        PlacedLesson wednesdayLast = lessonOf(4, GALATSI, wed(18, 19), 2);

        Rearrangement week = rearranger.rearrange(change(week(student(2, tue(17, 18)),
                student(3, wed(16, 17)), student(4, wed(17, 18), wed(18, 19))),
                List.of(cancelled, wednesdayFirst, wednesdayLast), withoutMakeUp(cancelled)));

        assertThat(week.moves()).isEmpty();
        assertThat(week.lessons()).containsExactly(wednesdayFirst, wednesdayLast);
        assertThat(week.score()).isEqualTo(new WeekScore(0, 60, 0, 0));
    }

    /**
     * Student 2's lesson of Tuesday 17:00 is made up. Tuesday 19:00 is a choice too, but a
     * make-up goes to another day: Wednesday 17:00, the student's third choice.
     */
    @Test
    void aMadeUpLessonGoesToAnotherDay() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));

        Rearrangement week = rearranger.rearrange(change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18), tue(19, 20), wed(17, 18))),
                List.of(first, cancelled), withMakeUp(cancelled)));

        assertThat(week.makeUps()).containsExactly(new LessonMove(cancelled, wed(17, 18)));
        assertThat(week.lessons()).containsExactly(first,
                lessonOf(2, GALATSI, wed(17, 18), 3));
        assertThat(week.score()).isEqualTo(new WeekScore(0, 0, 0, 0));
    }

    /** The lesson of 17:00 could only be made up at 17:30 or 18:00, the same day: listed. */
    @Test
    void aMakeUpNeverGoesBackToItsOwnDay() {
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));

        Rearrangement week = rearranger.rearrange(change(week(student(2, tue(17, 19))),
                List.of(cancelled), withMakeUp(cancelled)));

        assertThat(week.noMakeUp()).containsExactly(cancelled);
        assertThat(week.score()).isEqualTo(new WeekScore(1, 0, 0, 0));
    }

    /** Student 2 prefers only Tuesday 17:00, and can make Sunday 11:00, a spare hour. */
    @Test
    void aMadeUpLessonMayTakeTheSpareHours() {
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        WeekWindow sundayAtEleven = new WeekWindow(DayOfWeek.SUNDAY, LocalTime.of(11, 0),
                LocalTime.of(12, 0));
        WeekWindow sundayMorning = new WeekWindow(DayOfWeek.SUNDAY, LocalTime.of(11, 0),
                LocalTime.of(13, 0));

        Rearrangement week = rearranger.rearrange(new WeekChange(
                week(student(2, tue(17, 18))), List.of(cancelled),
                List.of(withMakeUp(cancelled)), new MakeupHours(List.of(sundayMorning),
                        Map.of(2L, List.of(sundayAtEleven))), Optional.empty()));

        assertThat(week.makeUps()).containsExactly(new LessonMove(cancelled, sundayAtEleven));
        assertThat(week.lessons()).containsExactly(
                lessonOf(2, GALATSI, sundayAtEleven, Seat.NOT_A_PREFERENCE));
    }

    /**
     * A pair at Tuesday 17:00-18:30. The teacher keeps Wednesday 21:00-23:00 spare; student 1
     * can make all of it, student 2 only from 21:30, so the pair goes to 21:30.
     */
    @Test
    void aGroupIsMadeUpInTheSpareHoursEveryMemberCanMake() {
        PlacedLesson pair = new PlacedLesson(ANCIENT_GREEK, tue(17, 0, 18, 30), 1, GALATSI,
                List.of(new Seat(1, 1), new Seat(2, 1)));

        Rearrangement week = rearranger.rearrange(new WeekChange(
                week(student(1, tue(17, 19)), student(2, tue(17, 19))), List.of(pair),
                List.of(withMakeUp(pair)), new MakeupHours(List.of(wed(21, 23)),
                        Map.of(1L, List.of(wed(21, 23)), 2L, List.of(wed(21, 30, 23, 0)))),
                Optional.empty()));

        assertThat(week.makeUps()).containsExactly(new LessonMove(pair, wed(21, 30, 23, 0)));
    }

    /**
     * Student 2 ticked Wednesday 21:00-22:00 and 22:00-23:00 apart. The lesson of 90 minutes
     * fits only across the two, which is fine: spare windows have no rank to disagree on.
     */
    @Test
    void touchingSpareWindowsOfAStudentCombine() {
        PlacedLesson longLesson = lessonOf(2, tue(17, 0, 18, 30));

        Rearrangement week = rearranger.rearrange(new WeekChange(week(student(2, tue(17, 19))),
                List.of(longLesson), List.of(withMakeUp(longLesson)),
                new MakeupHours(List.of(wed(21, 0, 22, 30)),
                        Map.of(2L, List.of(wed(21, 22), wed(22, 23)))), Optional.empty()));

        assertThat(week.makeUps()).containsExactly(
                new LessonMove(longLesson, wed(21, 0, 22, 30)));
    }

    /**
     * The only common time of the pair is Wednesday 19:00-20:30, an offered hour that was spare
     * when student 2 answered: student 1's second choice, and a spare window of student 2.
     */
    @Test
    void aGroupMayMixAPreferenceAndASpareWindow() {
        WeekWindow evening = wed(19, 0, 20, 30);
        PlacedLesson pair = new PlacedLesson(ANCIENT_GREEK, tue(17, 0, 18, 30), 1, GALATSI,
                List.of(new Seat(1, 1), new Seat(2, 1)));

        Rearrangement week = rearranger.rearrange(new WeekChange(
                week(student(1, tue(17, 19), evening), student(2, tue(17, 19))), List.of(pair),
                List.of(withMakeUp(pair)), new MakeupHours(List.of(),
                        Map.of(2L, List.of(evening))), Optional.empty()));

        assertThat(week.lessons()).containsExactly(new PlacedLesson(ANCIENT_GREEK, evening, 1,
                GALATSI, List.of(new Seat(1, 2), new Seat(2, Seat.NOT_A_PREFERENCE))));
    }

    /** The teacher has spare hours, but student 2 did not say they can make them: listed. */
    @Test
    void spareHoursTheStudentCannotMakeAreNotUsed() {
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));

        Rearrangement week = rearranger.rearrange(new WeekChange(week(student(2, tue(17, 18))),
                List.of(cancelled), List.of(withMakeUp(cancelled)),
                new MakeupHours(List.of(wed(21, 23)), Map.of()), Optional.empty()));

        assertThat(week.noMakeUp()).containsExactly(cancelled);
    }

    /** Student 2 could make Sunday, but the teacher no longer keeps Sunday spare: listed. */
    @Test
    void aStudentsSpareWindowOutsideTheTeachersHoursIsNotUsed() {
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        WeekWindow sunday = new WeekWindow(DayOfWeek.SUNDAY, LocalTime.of(11, 0),
                LocalTime.of(12, 0));

        Rearrangement week = rearranger.rearrange(new WeekChange(week(student(2, tue(17, 18))),
                List.of(cancelled), List.of(withMakeUp(cancelled)),
                new MakeupHours(List.of(wed(21, 23)), Map.of(2L, List.of(sunday))),
                Optional.empty()));

        assertThat(week.noMakeUp()).containsExactly(cancelled);
    }

    /**
     * Tuesday is offered 15:00-17:00 and 18:00-21:00, with 17:00-18:00 a spare hour; 16:00
     * goes. Student 3 likes 17:00 best and would wait less there, but spare hours are for the
     * lessons made up: the three hours' wait stays.
     */
    @Test
    void anotherLessonNeverTakesTheSpareHours() {
        PlacedLesson first = lessonOf(1, tue(15, 16));
        PlacedLesson cancelled = lessonOf(2, tue(16, 17));
        PlacedLesson last = lessonOf(3, GALATSI, tue(19, 20), 2);
        ScheduleProblem week = new ScheduleProblem(List.of(tue(15, 17), tue(18, 21)),
                LESSON_MINUTES, List.of(student(1, tue(15, 16)), student(2, tue(16, 17)),
                        student(3, tue(17, 18), tue(19, 20))), NO_TRAVEL);

        Rearrangement rearranged = rearranger.rearrange(new WeekChange(week,
                List.of(first, cancelled, last), List.of(withoutMakeUp(cancelled)),
                new MakeupHours(List.of(tue(17, 18)), Map.of(3L, List.of(tue(17, 18)))),
                Optional.empty()));

        assertThat(rearranged.moves()).isEmpty();
        assertThat(rearranged.score()).isEqualTo(new WeekScore(0, 180, 0, 0));
    }

    /** Student 2 can make no other time: the lesson is listed, the others stay. */
    @Test
    void aMakeUpWithNoTimeIsListed() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));

        Rearrangement week = rearranger.rearrange(change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18))), List.of(first, cancelled), withMakeUp(cancelled)));

        assertThat(week.noMakeUp()).containsExactly(cancelled);
        assertThat(week.lessons()).containsExactly(first);
        assertThat(week.score()).isEqualTo(new WeekScore(1, 0, 0, 0));
    }

    /**
     * Student 1 has Ancient Greek twice, Tuesday and Wednesday at 16:00; Wednesday's is made
     * up. The only other choice is Tuesday 18:00, where the student already has the subject.
     */
    @Test
    void aMakeUpNeverGivesAStudentASubjectTwiceADay() {
        PlacedLesson tuesday = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(1, wed(16, 17));
        Learner twice = new Learner(1, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 2, GroupChoice.ALONE)),
                List.of(tue(16, 17), wed(16, 17), tue(18, 19)));

        Rearrangement week = rearranger.rearrange(change(week(twice),
                List.of(tuesday, cancelled), withMakeUp(cancelled)));

        assertThat(week.noMakeUp()).containsExactly(cancelled);
        assertThat(week.lessons()).containsExactly(tuesday);
    }

    /**
     * 16, 17, 18 and 19 on Tuesday; 17 goes without a make-up. Student 3 alone at 17 would
     * leave 18-19 empty; with student 4 at 18 too, no wait is left. Waiting comes before
     * moving students: two move to save an hour.
     */
    @Test
    void lessWaitingComesBeforeFewerStudentsMoved() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson third = lessonOf(3, GALATSI, tue(18, 19), 2);
        PlacedLesson fourth = lessonOf(4, GALATSI, tue(19, 20), 2);

        Rearrangement week = rearranger.rearrange(change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18)), student(3, tue(17, 18), tue(18, 19)),
                student(4, tue(18, 19), tue(19, 20))),
                List.of(first, cancelled, third, fourth), withoutMakeUp(cancelled)));

        assertThat(week.moves()).containsExactly(new LessonMove(third, tue(17, 18)),
                new LessonMove(fourth, tue(18, 19)));
        assertThat(week.score()).isEqualTo(new WeekScore(0, 0, 2, 0));
    }

    /**
     * Tuesday: Galatsi 16:00, Kypseli 17:30, Galatsi 19:00, and 20:00 goes. With the two of
     * Galatsi together (19:00 to 17:00, Kypseli to 18:30) the teacher would travel 30 minutes
     * instead of 60, without waiting more, but two students would move: fewer students moved
     * comes before less travel.
     */
    @Test
    void fewerStudentsMovedComesBeforeLessTravel() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson inKypseli = lessonOf(2, KYPSELI, tue(17, 30, 18, 30), 2);
        PlacedLesson third = lessonOf(3, GALATSI, tue(19, 20), 2);
        PlacedLesson cancelled = lessonOf(4, tue(20, 21));
        ScheduleProblem week = new ScheduleProblem(OFFERED, LESSON_MINUTES, List.of(
                student(1, tue(16, 17)),
                student(2, KYPSELI, tue(18, 30, 19, 30), tue(17, 30, 18, 30)),
                student(3, tue(17, 18), tue(19, 20)), student(4, tue(20, 21))),
                HALF_AN_HOUR_TO_KYPSELI);

        Rearrangement rearranged = rearranger.rearrange(change(week,
                List.of(first, inKypseli, third, cancelled), withoutMakeUp(cancelled)));

        assertThat(rearranged.moves()).isEmpty();
        assertThat(rearranged.score()).isEqualTo(new WeekScore(0, 0, 0, 60));
    }

    /** As in the first test, but 17:00 is forbidden to student 3: the gap stays. */
    @Test
    void aLessonNeverMovesToAForbiddenTime() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson last = lessonOf(3, GALATSI, tue(18, 19), 2);
        ScheduleProblem week = week(student(1, tue(16, 17)), student(2, tue(17, 18)),
                student(3, tue(17, 18), tue(18, 19)))
                .withAdjustments(new Adjustments(List.of(),
                        List.of(new ForbiddenTime(3, ANCIENT_GREEK, tue(17, 18)))));

        Rearrangement rearranged = rearranger.rearrange(change(week,
                List.of(first, cancelled, last), withoutMakeUp(cancelled)));

        assertThat(rearranged.moves()).isEmpty();
        assertThat(rearranged.score()).isEqualTo(new WeekScore(0, 60, 0, 0));
    }

    /**
     * As in the first test, but student 3 is no longer in the data (deleted since): with no
     * preferences to go by, the lesson stays where it is.
     */
    @Test
    void aLessonOfAStudentNoLongerInTheDataStays() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson last = lessonOf(3, GALATSI, tue(18, 19), 2);

        Rearrangement week = rearranger.rearrange(change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18))), List.of(first, cancelled, last),
                withoutMakeUp(cancelled)));

        assertThat(week.moves()).isEmpty();
        assertThat(week.lessons()).containsExactly(first, last);
    }

    /**
     * 16, 17 and 18, and 17 goes; student 1 likes 17:00 best, student 3 can only make 18:00.
     * Before the week begins student 1 moves to 17:00. At 16:10 the lesson of 16:00 has begun
     * and stays, so the hour's wait stays too.
     */
    @Test
    void aLessonThatHasBegunStays() {
        PlacedLesson first = lessonOf(1, GALATSI, tue(16, 17), 2);
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson last = lessonOf(3, tue(18, 19));
        ScheduleProblem week = week(student(1, tue(17, 18), tue(16, 17)),
                student(2, tue(17, 18)), student(3, tue(18, 19)));
        List<PlacedLesson> timetable = List.of(first, cancelled, last);

        Rearrangement beforeTheWeek = rearranger.rearrange(change(week, timetable,
                withoutMakeUp(cancelled)));
        Rearrangement atTenPastFour = rearranger.rearrange(changeAt(tuesdayAt(16, 10), week,
                timetable, withoutMakeUp(cancelled)));

        assertThat(beforeTheWeek.moves()).containsExactly(new LessonMove(first, tue(17, 18)));
        assertThat(atTenPastFour.moves()).isEmpty();
        assertThat(atTenPastFour.score()).isEqualTo(new WeekScore(0, 60, 0, 0));
    }

    /**
     * 17, 18 and 19; 18 goes, and student 1 likes 18:00 best. At 17:00 exactly the lesson of
     * 17:00 is starting: it stays.
     */
    @Test
    void aLessonStartingRightNowStays() {
        PlacedLesson first = lessonOf(1, GALATSI, tue(17, 18), 2);
        PlacedLesson cancelled = lessonOf(2, tue(18, 19));
        PlacedLesson last = lessonOf(3, tue(19, 20));
        ScheduleProblem week = week(student(1, tue(18, 19), tue(17, 18)),
                student(2, tue(18, 19)), student(3, tue(19, 20)));

        Rearrangement atFive = rearranger.rearrange(changeAt(tuesdayAt(17, 0), week,
                List.of(first, cancelled, last), withoutMakeUp(cancelled)));

        assertThat(atFive.moves()).isEmpty();
        assertThat(atFive.score()).isEqualTo(new WeekScore(0, 60, 0, 0));
    }

    /**
     * Wednesday's 20:00 is made up; student 2 can also make Tuesday 17:00-18:30, so 17:00 or
     * 17:30. On Tuesday at 17:05, 17:00 has passed: 17:30, the only time left.
     */
    @Test
    void aMakeUpStartsAfterNow() {
        PlacedLesson cancelled = lessonOf(2, wed(20, 21));
        Learner evening = student(2, wed(20, 21), tue(17, 0, 18, 30));

        Rearrangement week = rearranger.rearrange(changeAt(tuesdayAt(17, 5), week(evening),
                List.of(cancelled), withMakeUp(cancelled)));

        assertThat(week.makeUps()).containsExactly(
                new LessonMove(cancelled, tue(17, 30, 18, 30)));
    }

    /** Late on Sunday nothing can move any more: the week stays as it is. */
    @Test
    void lateOnSundayNothingMoves() {
        PlacedLesson lesson = lessonOf(1, tue(16, 17));
        WeekMoment sundayNight = new WeekMoment(DayOfWeek.SUNDAY, LocalTime.of(23, 50));

        Rearrangement week = rearranger.rearrange(changeAt(sundayNight,
                week(student(1, tue(16, 17))), List.of(lesson)));

        assertThat(week.lessons()).containsExactly(lesson);
        assertThat(week.moves()).isEmpty();
    }

    /** A pair at 16:00-17:30 made up: the whole pair moves, to the one time both can make. */
    @Test
    void aGroupMadeUpMovesWhole() {
        WeekWindow pairTime = tue(16, 0, 17, 30);
        WeekWindow evening = wed(19, 0, 20, 30);
        PlacedLesson pair = new PlacedLesson(ANCIENT_GREEK, pairTime, 1, GALATSI,
                List.of(new Seat(1, 1), new Seat(2, 1)));
        Learner first = new Learner(1, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.GROUP)),
                List.of(pairTime, evening));
        Learner second = new Learner(2, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.GROUP)),
                List.of(pairTime, wed(19, 21)));

        Rearrangement week = rearranger.rearrange(change(week(first, second), List.of(pair),
                withMakeUp(pair)));

        assertThat(week.makeUps()).containsExactly(new LessonMove(pair, evening));
        assertThat(week.lessons()).containsExactly(new PlacedLesson(ANCIENT_GREEK, evening, 1,
                GALATSI, List.of(new Seat(1, 2), new Seat(2, 2))));
    }

    /**
     * Student 1 in Galatsi on Wednesday until 17:00; Tuesday's lesson in Kypseli, 30 minutes
     * away, is made up on Wednesday. 17:00 leaves no time for the trip, so 17:30, with no wait
     * after the trip.
     */
    @Test
    void aMakeUpLeavesTimeForTheTrip() {
        PlacedLesson wednesday = lessonOf(1, wed(16, 17));
        PlacedLesson cancelled = lessonOf(2, KYPSELI, tue(19, 20), 1);
        ScheduleProblem week = new ScheduleProblem(OFFERED, LESSON_MINUTES, List.of(
                student(1, wed(16, 17)),
                student(2, KYPSELI, tue(19, 20), wed(17, 0, 18, 30))), HALF_AN_HOUR_TO_KYPSELI);

        Rearrangement rearranged = rearranger.rearrange(change(week,
                List.of(wednesday, cancelled), withMakeUp(cancelled)));

        assertThat(rearranged.makeUps()).containsExactly(
                new LessonMove(cancelled, wed(17, 30, 18, 30)));
        assertThat(rearranged.score()).isEqualTo(new WeekScore(0, 0, 0, 30));
    }

    /**
     * The school takes Wednesday 17:00-19:00; spare hours put over it by mistake are left out,
     * so the make-up goes to 19:00, right after the school, in the same region.
     */
    @Test
    void aMakeUpNeverTakesTheSchoolsHours() {
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        School school = new School(GALATSI, List.of(wed(17, 19)));
        ScheduleProblem week = new ScheduleProblem(List.of(tue(15, 21), wed(15, 17),
                wed(19, 21)), LESSON_MINUTES, List.of(student(2, tue(17, 18), wed(17, 20))),
                NO_TRAVEL, Optional.of(school));

        Rearrangement rearranged = rearranger.rearrange(new WeekChange(week,
                List.of(cancelled), List.of(withMakeUp(cancelled)),
                new MakeupHours(List.of(wed(17, 19)), Map.of(2L, List.of(wed(17, 19)))),
                Optional.empty()));

        assertThat(rearranged.makeUps()).containsExactly(new LessonMove(cancelled, wed(19, 20)));
    }

    /** Two cancellations at once: 16:00 made up on Wednesday, 17:00 gone; 18:00 stays. */
    @Test
    void twoCancellationsAtOnce() {
        PlacedLesson early = lessonOf(1, tue(16, 17));
        PlacedLesson gone = lessonOf(2, tue(17, 18));
        PlacedLesson last = lessonOf(3, tue(18, 19));

        Rearrangement week = rearranger.rearrange(change(week(
                student(1, tue(16, 17), wed(19, 20)), student(2, tue(17, 18)),
                student(3, tue(18, 19))), List.of(early, gone, last),
                withMakeUp(early), withoutMakeUp(gone)));

        assertThat(week.makeUps()).containsExactly(new LessonMove(early, wed(19, 20)));
        assertThat(week.lessons()).containsExactly(last, lessonOf(1, GALATSI, wed(19, 20), 2));
        assertThat(week.score()).isEqualTo(new WeekScore(0, 0, 0, 0));
    }

    @Test
    void theSameChangeAlwaysGivesTheSameWeek() {
        PlacedLesson first = lessonOf(1, tue(16, 17));
        PlacedLesson cancelled = lessonOf(2, tue(17, 18));
        PlacedLesson last = lessonOf(3, GALATSI, tue(19, 20), 3);
        WeekChange change = change(week(student(1, tue(16, 17)),
                student(2, tue(17, 18), wed(16, 17), wed(18, 19)),
                student(3, tue(17, 18), tue(18, 19), tue(19, 20))),
                List.of(first, cancelled, last), withMakeUp(cancelled));

        assertThat(rearranger.rearrange(change)).isEqualTo(rearranger.rearrange(change));
    }

    /**
     * Galatsi until 17:00, then Kypseli at 17:00: built when the trip took no time, both begun
     * by Wednesday, and today the trip takes half an hour. The week as it stands breaks
     * today's rules and nothing may move: no week at all.
     */
    @Test
    void aWeekThatBreaksTheRulesAsItStandsHasNoRearrangement() {
        PlacedLesson one = lessonOf(1, tue(16, 17));
        PlacedLesson other = lessonOf(2, KYPSELI, tue(17, 18), 1);
        ScheduleProblem week = new ScheduleProblem(OFFERED, LESSON_MINUTES, List.of(
                student(1, tue(16, 17)), student(2, KYPSELI, tue(17, 18))),
                HALF_AN_HOUR_TO_KYPSELI);
        WeekChange change = changeAt(new WeekMoment(DayOfWeek.WEDNESDAY, LocalTime.NOON),
                week, List.of(one, other));

        assertThatThrownBy(() -> rearranger.rearrange(change))
                .isInstanceOf(NoScheduleFoundException.class);
    }

    @Test
    void aCancelledLessonMustBeOfTheTimetable() {
        ScheduleProblem week = week(student(1, tue(16, 17)));
        List<PlacedLesson> timetable = List.of(lessonOf(1, tue(16, 17)));
        List<Cancellation> elsewhere = List.of(withMakeUp(lessonOf(1, tue(17, 18))));

        assertThatThrownBy(() -> new WeekChange(week, timetable, elsewhere, MakeupHours.NONE,
                Optional.empty())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aLessonIsCancelledOnce() {
        PlacedLesson lesson = lessonOf(1, tue(16, 17));
        ScheduleProblem week = week(student(1, tue(16, 17)));
        List<Cancellation> twice = List.of(withMakeUp(lesson), withoutMakeUp(lesson));

        assertThatThrownBy(() -> new WeekChange(week, List.of(lesson), twice, MakeupHours.NONE,
                Optional.empty())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aLessonThatHasBegunCannotBeCancelled() {
        PlacedLesson lesson = lessonOf(1, tue(16, 17));
        ScheduleProblem week = week(student(1, tue(16, 17)));
        List<Cancellation> cancelled = List.of(withMakeUp(lesson));
        Optional<WeekMoment> atFour = Optional.of(tuesdayAt(16, 0));

        assertThatThrownBy(() -> new WeekChange(week, List.of(lesson), cancelled,
                MakeupHours.NONE, atFour)).isInstanceOf(IllegalArgumentException.class);
    }
}
