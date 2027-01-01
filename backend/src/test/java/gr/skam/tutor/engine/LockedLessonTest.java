package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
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
 *
 * <p>Locks are given oldest first, with ids 1, 2, 3 in that order; the newest wins.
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

    /** Only these lessons locked, oldest first, with ids from 1; nothing forbidden. */
    private static Adjustments locking(PlacedLesson... lessons) {
        return new Adjustments(IntStream.range(0, lessons.length)
                .mapToObj(index -> new LessonLock(index + 1L, lessons[index]))
                .toList(), List.of());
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

    /** A lock set aside for the data or the school. */
    private static Tuple setAside(LockConflict.Kind kind, PlacedLesson lesson) {
        return tuple(kind, lesson, Optional.empty());
    }

    /** A lock set aside for a newer lock that was kept. */
    private static Tuple setAside(LockConflict.Kind kind, PlacedLesson lesson,
            PlacedLesson newer) {
        return tuple(kind, lesson, Optional.of(newer));
    }

    /** Builds the timetable, checks the locks set aside, in week order, and returns it. */
    private Schedule assertSetAside(ScheduleProblem problem, Tuple... expected) {
        Schedule schedule = scheduler.schedule(problem);
        assertThat(schedule.setAsideLocks())
                .extracting(LockConflict::kind, conflict -> conflict.lock().lesson(),
                        conflict -> conflict.other().map(LessonLock::lesson))
                .containsExactly(expected);
        return schedule;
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
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 3, 0, 0));
        assertThat(schedule.setAsideLocks()).isEmpty();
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

    /** Set aside, the lock changes nothing: everyone gets the first choice. */
    @Test
    void aLockedLessonOutsideTheStudentsChoicesIsSetAside() {
        PlacedLesson atFive = lock(1, 17);

        Schedule schedule = assertSetAside(threeStudents().withAdjustments(locking(atFive)),
                setAside(LockConflict.Kind.NO_LONGER_FITS, atFive));

        assertStarts(schedule, 16, 17, 18);
    }

    @Test
    void aLockedLessonOfAStudentWhoLeftIsSetAside() {
        PlacedLesson ofAStudentWhoLeft = lock(99, 16);

        Schedule schedule = assertSetAside(
                threeStudents().withAdjustments(locking(ofAStudentWhoLeft)),
                setAside(LockConflict.Kind.NO_LONGER_FITS, ofAStudentWhoLeft));

        assertStarts(schedule, 16, 17, 18);
    }

    /**
     * Students 1 and 2 locked at 16:00, student 2 last: student 2 keeps 16:00 (third choice),
     * student 1 takes 19:00 (second). Every lock set aside is listed, in week order.
     */
    @Test
    void ofTwoOverlappingLocksTheNewestIsKept() {
        PlacedLesson notAChoice = lock(3, 19);
        PlacedLesson older = lock(1, 16);
        PlacedLesson newest = lock(2, 16);

        Schedule schedule = assertSetAside(
                threeStudents().withAdjustments(locking(notAChoice, older, newest)),
                setAside(LockConflict.Kind.OVERLAP, older, newest),
                setAside(LockConflict.Kind.NO_LONGER_FITS, notAChoice));

        assertStarts(schedule, 19, 16, 18);
    }

    /** The same two locks made in the other order: now student 1 keeps 16:00. */
    @Test
    void theNewestWinsWhateverTheWeekOrder() {
        PlacedLesson older = lock(2, 16);
        PlacedLesson newest = lock(1, 16);

        Schedule schedule = assertSetAside(threeStudents().withAdjustments(locking(older,
                newest)), setAside(LockConflict.Kind.OVERLAP, older, newest));

        assertStarts(schedule, 16, 17, 18);
        assertThat(schedule.setAsideLocks())
                .extracting(conflict -> conflict.lock().id(),
                        conflict -> conflict.other().map(LessonLock::id))
                .containsExactly(tuple(1L, Optional.of(2L)));
    }

    /**
     * The newest lock no longer fits, so it is set aside first and pushes nothing out: the
     * older lock it would overlap is kept.
     */
    @Test
    void aLockSetAsideForTheDataPushesNoOlderLockOut() {
        PlacedLesson older = lock(2, 16);
        PlacedLesson ofAStudentWhoLeft = lock(99, 16);

        Schedule schedule = assertSetAside(threeStudents().withAdjustments(locking(older,
                ofAStudentWhoLeft)), setAside(LockConflict.Kind.NO_LONGER_FITS,
                        ofAStudentWhoLeft));

        assertStarts(schedule, 19, 16, 18);
    }

    /**
     * A chain: 16:00, 16:30 and 17:00, oldest first. The newest keeps 17:00 and pushes out
     * 16:30, which then pushes out nothing: 16:00 ends as 17:00 starts, so it is kept. Checked
     * against every lock instead of the kept ones, 16:00 would be lost too.
     */
    @Test
    void aLockSetAsideForANewerOnePushesNoOlderLockOut() {
        WeekWindow halfPastFour = tueAt(LocalTime.of(16, 30), LocalTime.of(17, 30));
        Learner inBetween = new Learner(2, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)), List.of(halfPastFour));
        PlacedLesson oldest = lock(1, 16);
        PlacedLesson middle = lock(2, GALATSI, halfPastFour);
        PlacedLesson newest = lock(3, 17);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(alone(1, 16), inBetween, alone(3, 17)), new TravelMatrix(List.of()));

        Schedule schedule = assertSetAside(problem.withAdjustments(locking(oldest, middle,
                newest)), setAside(LockConflict.Kind.OVERLAP, middle, newest));

        assertThat(schedule.lessons()).containsExactlyInAnyOrder(oldest, newest);
    }

    /** A student with two lessons a week, both locked on the same Tuesday: one is placed. */
    @Test
    void twoLockedLessonsOfASubjectOnOneDayForAStudent() {
        Learner twiceAWeek = new Learner(1, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 2, GroupChoice.ALONE)),
                List.of(tue(16, 17), tue(19, 20)));
        PlacedLesson early = lock(1, 16);
        PlacedLesson late = lock(1, 19);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(twiceAWeek), new TravelMatrix(List.of()));

        Schedule schedule = assertSetAside(problem.withAdjustments(locking(early, late)),
                setAside(LockConflict.Kind.SAME_SUBJECT_SAME_DAY, early, late));

        // The student's second choice: the seat's rank differs from the lock's, so the hour.
        assertThat(schedule.lessons())
                .extracting(lesson -> lesson.time().start().getHour())
                .containsExactly(19);
    }

    /** One lesson a week, locked on Thursday and then on Tuesday: Tuesday stays. */
    @Test
    void moreLockedLessonsThanTheStudentTakesAWeek() {
        WeekWindow thursday = at(DayOfWeek.THURSDAY, 16, 17);
        Learner onceAWeek = new Learner(1, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)),
                List.of(tue(16, 17), thursday));
        PlacedLesson onThursday = lock(1, GALATSI, thursday);
        PlacedLesson onTuesday = lock(1, 16);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21),
                at(DayOfWeek.THURSDAY, 16, 21)), LESSON_MINUTES, List.of(onceAWeek),
                new TravelMatrix(List.of()));

        Schedule schedule = assertSetAside(problem.withAdjustments(locking(onThursday,
                onTuesday)), setAside(LockConflict.Kind.MORE_THAN_LESSONS_PER_WEEK, onThursday));

        assertThat(schedule.lessons()).containsExactly(onTuesday);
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

        Schedule schedule = assertSetAside(problem.withAdjustments(locking(next, inGalatsi)),
                setAside(LockConflict.Kind.NO_TIME_TO_TRAVEL, next, inGalatsi));

        assertThat(schedule.lessons()).containsExactly(inGalatsi);
    }

    /**
     * The oldest lock, in Kypseli, goes between two kept ones in Galatsi: 30 minutes from the
     * one before it are enough, none to the one after it are not.
     */
    @Test
    void aLockBetweenTwoKeptOnesNeedsBothTrips() {
        WeekWindow halfPastFive = tueAt(LocalTime.of(17, 30), LocalTime.of(18, 30));
        WeekWindow halfPastSix = tueAt(LocalTime.of(18, 30), LocalTime.of(19, 30));
        Learner inKypseli = new Learner(2, "LYK_A", false, KYPSELI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)), List.of(halfPastFive));
        Learner late = new Learner(3, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)), List.of(halfPastSix));
        PlacedLesson between = lock(2, KYPSELI, halfPastFive);
        PlacedLesson first = lock(1, 16);
        PlacedLesson last = lock(3, GALATSI, halfPastSix);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(alone(1, 16), inKypseli, late),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))));

        Schedule schedule = assertSetAside(problem.withAdjustments(locking(between, first,
                last)), setAside(LockConflict.Kind.NO_TIME_TO_TRAVEL, between, last));

        assertThat(schedule.lessons()).containsExactlyInAnyOrder(first, last);
    }

    /** The school in Kypseli from 18:00, a locked lesson in Galatsi until 18:00. */
    @Test
    void noTimeForTheTripToTheSchool() {
        PlacedLesson untilSix = lock(1, 17);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 18)), LESSON_MINUTES,
                List.of(alone(1, 17)),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))),
                Optional.of(new School(KYPSELI, List.of(tue(18, 20)))));

        Schedule schedule = assertSetAside(problem.withAdjustments(locking(untilSix)),
                setAside(LockConflict.Kind.NO_TIME_TO_TRAVEL_TO_SCHOOL, untilSix));

        assertThat(schedule.lessons()).isEmpty();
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
     * candidate, but with these two alone nobody would be at home: kept, it would leave the
     * solver no timetable at all.
     */
    @Test
    void aLockedGroupWhoseHostMovedAwayIsSetAside() {
        PlacedLesson atTheOldHome = new PlacedLesson(ANCIENT_GREEK, forAPair(), 2, GALATSI,
                List.of(new Seat(2, 1), new Seat(3, 1)));
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(inGroup(1, GALATSI, forAPair()), inGroup(2, KYPSELI, forAPair()),
                        inGroup(3, KYPSELI, forAPair())),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))));

        Schedule schedule = assertSetAside(problem.withAdjustments(locking(atTheOldHome)),
                setAside(LockConflict.Kind.NO_LONGER_FITS, atTheOldHome));

        assertThat(schedule.lessons()).isNotEmpty().doesNotContain(atTheOldHome);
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

    /** An alternative is solved on the same problem, so it sets aside the same locks. */
    @Test
    void anAlternativeSetsAsideTheSameLocks() {
        ScheduleProblem problem = threeStudents().withAdjustments(locking(lock(1, 17)));
        Schedule best = scheduler.schedule(problem);

        assertThat(scheduler.alternative(problem, List.of(best)))
                .hasValueSatisfying(alternative -> assertThat(alternative.setAsideLocks())
                        .isEqualTo(best.setAsideLocks())
                        .hasSize(1));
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

        Schedule schedule = scheduler.schedule(problem.withAdjustments(locking(atFour,
                atHalfPastFive)));

        assertThat(schedule.lessons()).containsExactlyInAnyOrder(atFour, atHalfPastFive);
        assertThat(schedule.setAsideLocks()).isEmpty();
    }

    /** The school in Kypseli until 17:00, a locked lesson in Galatsi from 17:00. */
    @Test
    void noTimeForTheTripFromTheSchool() {
        PlacedLesson fromFive = lock(1, 17);
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(17, 19)), LESSON_MINUTES,
                List.of(alone(1, 17)),
                new TravelMatrix(List.of(new RegionTrip(GALATSI, KYPSELI, 30))),
                Optional.of(new School(KYPSELI, List.of(tue(16, 17)))));

        assertSetAside(problem.withAdjustments(locking(fromFive)),
                setAside(LockConflict.Kind.NO_TIME_TO_TRAVEL_TO_SCHOOL, fromFive));
    }

    /** Within the student's choice, but lessons start only at :00 or :30. */
    @Test
    void aLockAtAQuarterPastIsSetAside() {
        PlacedLesson quarterPast = lock(1, GALATSI,
                tueAt(LocalTime.of(16, 15), LocalTime.of(17, 15)));
        ScheduleProblem problem = new ScheduleProblem(List.of(tue(16, 21)), LESSON_MINUTES,
                List.of(new Learner(1, "LYK_A", false, GALATSI,
                        List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)),
                        List.of(tue(16, 18)))),
                new TravelMatrix(List.of()));

        assertSetAside(problem.withAdjustments(locking(quarterPast)),
                setAside(LockConflict.Kind.NO_LONGER_FITS, quarterPast));
    }
}
