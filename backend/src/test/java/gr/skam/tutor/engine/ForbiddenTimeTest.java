package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Forbidden times worked out on paper. The teacher offers Tuesday 16:00-21:00; every student
 * lives in Galatsi and takes one lesson of Ancient Greek a week, 60 minutes alone and 90 for
 * two.
 */
class ForbiddenTimeTest {

    private static final long ANCIENT_GREEK = 10L;
    private static final long MATHS = 20L;
    private static final long GALATSI = 1L;
    private static final List<Integer> LESSON_MINUTES = List.of(60, 90, 120);

    private final Scheduler scheduler = new CpSatScheduler();

    private static WeekWindow tue(int startHour, int startMinute, int endHour, int endMinute) {
        return new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(startHour, startMinute),
                LocalTime.of(endHour, endMinute));
    }

    private static WeekWindow hour(int startHour) {
        return tue(startHour, 0, startHour + 1, 0);
    }

    private static Learner student(long id, GroupChoice grouping, WeekWindow... choices) {
        return new Learner(id, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, grouping)), List.of(choices));
    }

    private static Learner alone(long id, int... choiceHours) {
        return student(id, GroupChoice.ALONE, Arrays.stream(choiceHours)
                .mapToObj(ForbiddenTimeTest::hour)
                .toArray(WeekWindow[]::new));
    }

    /** Student 1, alone, Ancient Greek and Maths once a week each, at 16:00 or 17:00. */
    private static Learner twoSubjects() {
        return new Learner(1, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE),
                        new Course(MATHS, 1, GroupChoice.ALONE)), List.of(hour(16), hour(17)));
    }

    private static ScheduleProblem problem(Learner... learners) {
        return new ScheduleProblem(List.of(tue(16, 0, 21, 0)), LESSON_MINUTES, List.of(learners),
                new TravelMatrix(List.of()));
    }

    private static Adjustments forbidding(ForbiddenTime... times) {
        return new Adjustments(List.of(), List.of(times));
    }

    private static ForbiddenTime ancientGreek(long learnerId, WeekWindow time) {
        return new ForbiddenTime(learnerId, ANCIENT_GREEK, time);
    }

    private static List<Integer> startHours(Schedule schedule) {
        return schedule.lessons().stream()
                .map(lesson -> lesson.time().start().getHour())
                .toList();
    }

    /** 16:00 is forbidden, so the student gets the second choice, 18:00. */
    @Test
    void aForbiddenTimeSendsTheStudentToTheNextChoice() {
        ScheduleProblem problem = problem(alone(1, 16, 18))
                .withAdjustments(forbidding(ancientGreek(1, hour(16))));

        Schedule schedule = scheduler.schedule(problem);

        assertThat(startHours(schedule)).containsExactly(18);
        assertThat(schedule.lessons().getFirst().seats()).containsExactly(new Seat(1, 2));
    }

    /**
     * The first choice is 16:00-17:30, the second 17:00-18:00, and 16:00-17:00 is forbidden.
     * 16:30, still in the first choice, overlaps the forbidden hour, so the lesson takes the
     * second choice, 17:00.
     */
    @Test
    void aLessonDoesNotComeBackHalfAnHourLater() {
        ScheduleProblem problem = problem(student(1, GroupChoice.ALONE, tue(16, 0, 17, 30),
                hour(17))).withAdjustments(forbidding(ancientGreek(1, hour(16))));

        assertThat(scheduler.schedule(problem).lessons())
                .extracting(lesson -> lesson.time().start())
                .containsExactly(LocalTime.of(17, 0));
    }

    /** Forbidding the pair's lesson moves both students, together, to their second choice. */
    @Test
    void forbiddingAGroupLessonMovesTheWholeGroup() {
        WeekWindow early = tue(16, 0, 17, 30);
        WeekWindow late = tue(18, 0, 19, 30);
        ScheduleProblem problem = problem(student(1, GroupChoice.GROUP, early, late),
                student(2, GroupChoice.GROUP, early, late));
        PlacedLesson pair = scheduler.schedule(problem).lessons().getFirst();
        assertThat(pair.time()).isEqualTo(early);

        Schedule moved = scheduler.schedule(problem.withAdjustments(
                new Adjustments(List.of(), ForbiddenTime.allOf(pair))));

        assertThat(moved.lessons())
                .extracting(PlacedLesson::time, lesson -> lesson.seats().size())
                .containsExactly(tuple(late, 2));
    }

    /** Forbidden to student 3 only: students 1 and 2 still meet then, and 3 is left out. */
    @Test
    void aGroupStillMeetsWithoutTheStudentWhoseTimeIsForbidden() {
        WeekWindow early = tue(16, 0, 17, 30);
        ScheduleProblem problem = problem(student(1, GroupChoice.GROUP, early),
                student(2, GroupChoice.GROUP, early), student(3, GroupChoice.GROUP, early))
                .withAdjustments(forbidding(ancientGreek(3, early)));

        Schedule schedule = scheduler.schedule(problem);

        assertThat(schedule.lessons())
                .extracting(PlacedLesson::time, PlacedLesson::seats)
                .containsExactly(tuple(early, List.of(new Seat(1, 1), new Seat(2, 1))));
        assertThat(schedule.unplaced()).containsExactly(new UnplacedLesson(3, ANCIENT_GREEK, 1));
    }

    /** Ancient Greek is forbidden at 16:00, Maths is not: they swap hours. */
    @Test
    void aForbiddenTimeLeavesTheStudentsOtherSubjectsFree() {
        ScheduleProblem problem = problem(twoSubjects())
                .withAdjustments(forbidding(ancientGreek(1, hour(16))));

        assertThat(scheduler.schedule(problem).lessons())
                .extracting(PlacedLesson::subjectId, lesson -> lesson.time().start().getHour())
                .containsExactlyInAnyOrder(tuple(ANCIENT_GREEK, 17), tuple(MATHS, 16));
    }

    /** A lock of Ancient Greek at 16:00 does not conflict with Maths forbidden at 16:00. */
    @Test
    void aLockConflictsOnlyWithAForbiddenTimeOfItsOwnSubject() {
        PlacedLesson atFour = new PlacedLesson(ANCIENT_GREEK, hour(16), 1, GALATSI,
                List.of(new Seat(1, 1)));
        ScheduleProblem problem = problem(twoSubjects()).withAdjustments(new Adjustments(
                List.of(new LessonLock(1L, atFour)),
                List.of(new ForbiddenTime(1, MATHS, hour(16)))));

        Schedule schedule = scheduler.schedule(problem);

        assertThat(schedule.lessons())
                .extracting(PlacedLesson::subjectId, lesson -> lesson.time().start().getHour())
                .containsExactlyInAnyOrder(tuple(ANCIENT_GREEK, 16), tuple(MATHS, 17));
        assertThat(schedule.setAsideLocks()).isEmpty();
    }

    /** The same forbidden times in another order, and twice, give the same timetable. */
    @Test
    void theOrderOfTheForbiddenTimesDoesNotMatter() {
        ScheduleProblem problem = problem(alone(1, 16, 17, 18), alone(2, 16, 17, 18),
                alone(3, 16, 17, 18));
        ForbiddenTime first = ancientGreek(1, hour(16));
        ForbiddenTime second = ancientGreek(2, hour(17));

        Schedule inOrder = scheduler.schedule(problem.withAdjustments(
                forbidding(first, second)));
        Schedule reversedTwice = scheduler.schedule(problem.withAdjustments(
                forbidding(second, first, second, first)));

        assertThat(reversedTwice).isEqualTo(inOrder);
    }

    /** With no other choice the lesson is left out, and the timetable is still built. */
    @Test
    void withNoOtherTimeTheLessonIsLeftOut() {
        Schedule schedule = scheduler.schedule(problem(alone(1, 16))
                .withAdjustments(forbidding(ancientGreek(1, hour(16)))));

        assertThat(schedule.lessons()).isEmpty();
        assertThat(schedule.unplaced()).containsExactly(new UnplacedLesson(1, ANCIENT_GREEK, 1));
    }

    /** Forbidding a student who left, or a subject the student dropped, changes nothing. */
    @Test
    void aForbiddenTimeOfAStudentOrSubjectNoLongerThereIsIgnored() {
        ScheduleProblem problem = problem(alone(1, 16)).withAdjustments(forbidding(
                ancientGreek(99, hour(16)), new ForbiddenTime(1, 77L, hour(16))));

        assertThat(startHours(scheduler.schedule(problem))).containsExactly(16);
    }

    /** The lock is set aside, and the student's only choice is forbidden: nothing is placed. */
    @Test
    void aLockOnAForbiddenTimeIsSetAside() {
        LessonLock atFour = new LessonLock(1L, new PlacedLesson(ANCIENT_GREEK, hour(16), 1,
                GALATSI, List.of(new Seat(1, 1))));
        ScheduleProblem problem = problem(alone(1, 16)).withAdjustments(new Adjustments(
                List.of(atFour), List.of(ancientGreek(1, tue(16, 30, 17, 30)))));

        Schedule schedule = scheduler.schedule(problem);

        assertThat(schedule.setAsideLocks()).containsExactly(
                new LockConflict(LockConflict.Kind.FORBIDDEN, atFour, Optional.empty()));
        assertThat(schedule.lessons()).isEmpty();
    }

    /**
     * Three students with first choices 17, 18 and 19 and the others in turn. An alternative
     * moves all three: one turn would give the first student 18:00, which is forbidden, so it
     * takes the other turn (19, 17, 18).
     */
    @Test
    void anAlternativeKeepsTheForbiddenTimes() {
        ScheduleProblem problem = problem(alone(1, 17, 18, 19), alone(2, 18, 19, 17),
                alone(3, 19, 17, 18)).withAdjustments(forbidding(ancientGreek(1, hour(18))));
        Schedule best = scheduler.schedule(problem);
        assertThat(startHours(best)).containsExactly(17, 18, 19);

        assertThat(scheduler.alternative(problem, List.of(best)))
                .hasValueSatisfying(alternative -> assertThat(alternative.lessons())
                        .extracting(lesson -> lesson.seats().getFirst().learnerId(),
                                lesson -> lesson.time().start().getHour())
                        .containsExactly(tuple(2L, 17), tuple(3L, 18), tuple(1L, 19)));
    }
}
