package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Locked lessons worked out on paper. Unless a test says otherwise, the teacher offers
 * Tuesday 16:00-21:00 and three students of Galatsi take one lesson of Ancient Greek alone
 * (60 minutes), with these one-hour choices:
 *
 * <pre>
 *            1st    2nd    3rd
 * student 1  16:00  19:00  18:00
 * student 2  17:00  20:00  16:00
 * student 3  18:00  16:00  17:00
 * </pre>
 */
class LockedLessonTest {

    private static final long ANCIENT_GREEK = 10L;
    private static final long GALATSI = 1L;
    private static final long KYPSELI = 2L;
    private static final List<Integer> LESSON_MINUTES = List.of(60, 90, 120);

    private final Scheduler scheduler = new CpSatScheduler();

    private static WeekWindow tue(int startHour, int endHour) {
        return at(DayOfWeek.TUESDAY, startHour, endHour);
    }

    private static WeekWindow at(DayOfWeek day, int startHour, int endHour) {
        return new WeekWindow(day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }

    /** Tuesday, with minutes, for times off the hour. */
    private static WeekWindow tueAt(LocalTime start, LocalTime end) {
        return new WeekWindow(DayOfWeek.TUESDAY, start, end);
    }

    /** Tuesday 16:00-17:30, long enough for a lesson of two (90 minutes). */
    private static WeekWindow forAPair() {
        return tueAt(LocalTime.of(16, 0), LocalTime.of(17, 30));
    }

    /** A student who wants a group, with one choice. */
    private static Learner inGroup(long id, long regionId, WeekWindow choice) {
        return new Learner(id, "LYK_A", false, regionId,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.GROUP)), List.of(choice));
    }

    private static Learner alone(long id, int... choiceHours) {
        return new Learner(id, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)), Arrays.stream(
                        choiceHours).mapToObj(hour -> tue(hour, hour + 1)).toList());
    }

    private static ScheduleProblem threeStudents() {
        return new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(alone(1, 16, 19, 18), alone(2, 17, 20, 16), alone(3, 18, 16, 17)),
                new TravelMatrix(List.of()));
    }

    /** Only these lessons locked, nothing forbidden. */
    private static Adjustments locking(PlacedLesson... lessons) {
        return new Adjustments(List.of(lessons), List.of());
    }

    /** A lesson alone for a student, at home in {@code regionId}. */
    private static PlacedLesson lock(long learnerId, long regionId, WeekWindow time) {
        // The rank is the engine's to tell; a lock does not compare it.
        return new PlacedLesson(ANCIENT_GREEK, time, learnerId, regionId,
                List.of(new Seat(learnerId, 1)));
    }

    private static PlacedLesson lock(long learnerId, int startHour) {
        return lock(learnerId, GALATSI, tue(startHour, startHour + 1));
    }

    private static void assertStarts(Schedule schedule, int first, int second, int third) {
        assertThat(schedule.lessons())
                .extracting(lesson -> lesson.seats().getFirst().learnerId(),
                        lesson -> lesson.time().start().getHour())
                .containsExactlyInAnyOrder(tuple(1L, first), tuple(2L, second),
                        tuple(3L, third));
    }

    private void assertConflicts(ScheduleProblem problem, LockConflict... expected) {
        assertThatThrownBy(() -> scheduler.schedule(problem))
                .isInstanceOfSatisfying(LockedLessonsException.class,
                        thrown -> assertThat(thrown.getConflicts()).containsExactly(expected));
    }

    /**
     * Student 1 locked at 18:00, the third choice: student 3 gives up 18:00 for the second
     * choice, 16:00, and student 2 keeps 17:00. Two steps for student 1 and one for student 3.
     */
    @Test
    void aLockedLessonStaysAndTheOthersAreArrangedAroundIt() {
        Schedule schedule = scheduler.schedule(threeStudents()
                .withAdjustments(locking(lock(1, 18))));

        assertStarts(schedule, 18, 17, 16);
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 3, 0));
    }

    /** Unlocked, the same problem gives everyone the first choice. */
    @Test
    void withNoLocksTheProblemIsAsBefore() {
        ScheduleProblem unlocked = threeStudents().withAdjustments(locking(lock(1, 18)))
                .withAdjustments(Adjustments.NONE);

        assertStarts(scheduler.schedule(unlocked), 16, 17, 18);
    }

    /** With three lessons all three must move, and the locked one cannot. */
    @Test
    void anAlternativeNeverMovesALockedLesson() {
        ScheduleProblem locked = threeStudents().withAdjustments(locking(lock(1, 16)));
        Schedule best = scheduler.schedule(locked);
        assertStarts(best, 16, 17, 18);

        assertThat(scheduler.alternative(locked, List.of(best))).isEmpty();
    }

    @Test
    void aLockedLessonOutsideTheStudentsChoicesNoLongerFits() {
        PlacedLesson atFive = lock(1, 17);

        assertConflicts(threeStudents().withAdjustments(locking(atFive)),
                new LockConflict(LockConflict.Kind.NO_LONGER_FITS, atFive, Optional.empty()));
    }

    @Test
    void aLockedLessonOfAStudentWhoLeftNoLongerFits() {
        PlacedLesson ofAStudentWhoLeft = lock(99, 16);

        assertConflicts(threeStudents().withAdjustments(locking(ofAStudentWhoLeft)),
                new LockConflict(LockConflict.Kind.NO_LONGER_FITS, ofAStudentWhoLeft,
                        Optional.empty()));
    }

    /** Every conflict is listed, in week order, not only the first one found. */
    @Test
    void overlappingLocksAreListedWithTheOthersInWeekOrder() {
        PlacedLesson notAChoice = lock(3, 19);
        PlacedLesson first = lock(1, 16);
        PlacedLesson overlapping = lock(2, 16);

        assertConflicts(threeStudents().withAdjustments(locking(notAChoice, first, overlapping)),
                new LockConflict(LockConflict.Kind.OVERLAP, overlapping, Optional.of(first)),
                new LockConflict(LockConflict.Kind.NO_LONGER_FITS, notAChoice,
                        Optional.empty()));
    }

    /** A student with two lessons a week, both locked on the same Tuesday. */
    @Test
    void twoLockedLessonsOfASubjectOnOneDayForAStudent() {
        Learner twiceAWeek = new Learner(1, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 2, GroupChoice.ALONE)),
                List.of(tue(16, 17), tue(19, 20)));
        PlacedLesson early = lock(1, 16);
        PlacedLesson late = lock(1, 19);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(twiceAWeek), new TravelMatrix(List.of()));

        assertConflicts(problem.withAdjustments(locking(early, late)),
                new LockConflict(LockConflict.Kind.SAME_SUBJECT_SAME_DAY, late,
                        Optional.of(early)));
    }

    /** One lesson a week, locked on Tuesday and on Thursday: the second is one too many. */
    @Test
    void moreLockedLessonsThanTheStudentTakesAWeek() {
        WeekWindow thursday = at(DayOfWeek.THURSDAY, 16, 17);
        Learner onceAWeek = new Learner(1, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)),
                List.of(tue(16, 17), thursday));
        PlacedLesson onThursday = lock(1, GALATSI, thursday);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21),
                at(DayOfWeek.THURSDAY, 16, 21)), LESSON_MINUTES, List.of(onceAWeek),
                new TravelMatrix(List.of()));

        assertConflicts(problem.withAdjustments(locking(onThursday, lock(1, 16))),
                new LockConflict(LockConflict.Kind.MORE_THAN_LESSONS_PER_WEEK, onThursday,
                        Optional.empty()));
    }

    /** Galatsi at 16:00, Kypseli at 17:00, and 30 minutes between them. */
    @Test
    void noTimeForTheTripBetweenTwoLockedLessons() {
        Learner inKypseli = new Learner(2, "LYK_A", false, KYPSELI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)),
                List.of(tue(17, 18)));
        PlacedLesson inGalatsi = lock(1, 16);
        PlacedLesson next = lock(2, KYPSELI, tue(17, 18));
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(alone(1, 16), inKypseli),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))));

        assertConflicts(problem.withAdjustments(locking(next, inGalatsi)),
                new LockConflict(LockConflict.Kind.NO_TIME_TO_TRAVEL, next,
                        Optional.of(inGalatsi)));
    }

    /** The school in Kypseli from 18:00, a locked lesson in Galatsi until 18:00. */
    @Test
    void noTimeForTheTripToTheSchool() {
        PlacedLesson untilSix = lock(1, 17);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 18)), LESSON_MINUTES,
                List.of(alone(1, 17)),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))),
                Optional.of(new School(KYPSELI, List.of(tue(18, 20)))));

        assertConflicts(problem.withAdjustments(locking(untilSix)),
                new LockConflict(LockConflict.Kind.NO_TIME_TO_TRAVEL_TO_SCHOOL, untilSix,
                        Optional.empty()));
    }

    @Test
    void aLockedLessonWithTimeForTheTripIsKept() {
        PlacedLesson untilFive = lock(1, 16);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 18)), LESSON_MINUTES,
                List.of(alone(1, 16, 17)),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))),
                Optional.of(new School(KYPSELI, List.of(tue(18, 20)))));

        assertThat(scheduler.schedule(problem.withAdjustments(locking(untilFive))).lessons())
                .extracting(lesson -> lesson.time().start().getHour())
                .containsExactly(16);
    }

    /**
     * Students 2 and 3 were locked together at the home of student 2 in Galatsi, and both have
     * moved to Kypseli since. Student 1 still lives in Galatsi, so a lesson there is still a
     * candidate, but with these two alone nobody would be at home: the solver would find no
     * timetable at all.
     */
    @Test
    void aLockedGroupWhoseHostMovedAwayNoLongerFits() {
        PlacedLesson atTheOldHome = new PlacedLesson(ANCIENT_GREEK, forAPair(), 2, GALATSI,
                List.of(new Seat(2, 1), new Seat(3, 1)));
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(inGroup(1, GALATSI, forAPair()), inGroup(2, KYPSELI, forAPair()),
                        inGroup(3, KYPSELI, forAPair())),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))));

        assertConflicts(problem.withAdjustments(locking(atTheOldHome)),
                new LockConflict(LockConflict.Kind.NO_LONGER_FITS, atTheOldHome,
                        Optional.empty()));
    }

    /** Three could pair up only two at a time; the locked pair is the one that stays. */
    @Test
    void aLockedGroupKeepsItsStudentsAndHost() {
        PlacedLesson pair = new PlacedLesson(ANCIENT_GREEK, forAPair(), 1, GALATSI,
                List.of(new Seat(1, 1), new Seat(2, 1)));
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(inGroup(1, GALATSI, forAPair()), inGroup(2, KYPSELI, forAPair()),
                        inGroup(3, GALATSI, forAPair())),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))));

        assertThat(scheduler.schedule(problem.withAdjustments(locking(pair))).lessons())
                .containsExactly(pair);
    }

    /**
     * Students 1 and 3 both live in Galatsi; the pair was locked at the home of student 3, and
     * it stays there, though student 1 would be the host of an unlocked lesson.
     */
    @Test
    void aLockedGroupKeepsItsHostAmongTwoOfTheRegion() {
        PlacedLesson atTheHomeOfThree = new PlacedLesson(ANCIENT_GREEK, forAPair(), 3, GALATSI,
                List.of(new Seat(1, 1), new Seat(3, 1)));
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(inGroup(1, GALATSI, forAPair()), inGroup(3, GALATSI, forAPair())),
                new TravelMatrix(List.of()));

        assertThat(scheduler.schedule(problem.withAdjustments(locking(atTheHomeOfThree))).lessons())
                .containsExactly(atTheHomeOfThree);
    }

    /**
     * The same locked pair, and three students alone who can trade hours (18, 19 and 20 first,
     * then the next one round): the alternative moves the three and keeps the pair and host.
     */
    @Test
    void anAlternativeKeepsTheLockedHost() {
        PlacedLesson atTheHomeOfThree = new PlacedLesson(ANCIENT_GREEK, forAPair(), 3, GALATSI,
                List.of(new Seat(1, 1), new Seat(3, 1)));
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(inGroup(1, GALATSI, forAPair()), inGroup(3, GALATSI, forAPair()),
                        alone(4, 18, 19), alone(5, 19, 20), alone(6, 20, 18)),
                new TravelMatrix(List.of())).withAdjustments(locking(atTheHomeOfThree));
        Schedule best = scheduler.schedule(problem);

        assertThat(scheduler.alternative(problem, List.of(best)))
                .hasValueSatisfying(alternative -> assertThat(alternative.lessons())
                        .contains(atTheHomeOfThree)
                        .hasSize(4));
    }

    /**
     * A lesson alone and a lesson of two both last 60 minutes, so the same hour is a
     * candidate for each. A lock alone stays alone: the other student is not added to it.
     */
    @Test
    void aLockAloneDoesNotMatchAGroupOfTheSameLength() {
        PlacedLesson aloneAtFour = lock(1, 16);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)),
                List.of(60, 60, 120), List.of(inGroup(1, GALATSI, tue(16, 17)),
                        inGroup(2, GALATSI, tue(16, 17))), new TravelMatrix(List.of()));

        assertThat(scheduler.schedule(problem.withAdjustments(locking(aloneAtFour))).lessons())
                .containsExactly(aloneAtFour);
    }

    /** Galatsi until 17:00, Kypseli from 17:30, and exactly 30 minutes between them. */
    @Test
    void aGapExactlyAsLongAsTheTripIsEnough() {
        WeekWindow halfPastFive = tueAt(LocalTime.of(17, 30), LocalTime.of(18, 30));
        Learner inKypseli = new Learner(2, "LYK_A", false, KYPSELI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)), List.of(halfPastFive));
        PlacedLesson atFour = lock(1, 16);
        PlacedLesson atHalfPastFive = lock(2, KYPSELI, halfPastFive);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(alone(1, 16), inKypseli),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))));

        assertThat(scheduler.schedule(problem.withAdjustments(locking(atFour, atHalfPastFive)))
                .lessons())
                .containsExactlyInAnyOrder(atFour, atHalfPastFive);
    }

    /** The school in Kypseli until 17:00, a locked lesson in Galatsi from 17:00. */
    @Test
    void noTimeForTheTripFromTheSchool() {
        PlacedLesson fromFive = lock(1, 17);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(17, 19)), LESSON_MINUTES,
                List.of(alone(1, 17)),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))),
                Optional.of(new School(KYPSELI, List.of(tue(16, 17)))));

        assertConflicts(problem.withAdjustments(locking(fromFive)),
                new LockConflict(LockConflict.Kind.NO_TIME_TO_TRAVEL_TO_SCHOOL, fromFive,
                        Optional.empty()));
    }

    /** Within the student's choice, but lessons start only at :00 or :30. */
    @Test
    void aLockAtAQuarterPastNoLongerFits() {
        PlacedLesson quarterPast = lock(1, GALATSI,
                tueAt(LocalTime.of(16, 15), LocalTime.of(17, 15)));
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(new Learner(1, "LYK_A", false, GALATSI,
                        List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)),
                        List.of(tue(16, 18)))),
                new TravelMatrix(List.of()));

        assertConflicts(problem.withAdjustments(locking(quarterPast)),
                new LockConflict(LockConflict.Kind.NO_LONGER_FITS, quarterPast,
                        Optional.empty()));
    }

    @Test
    void anExceptionWithoutConflictsIsRefused() {
        assertThatThrownBy(() -> new LockedLessonsException(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
