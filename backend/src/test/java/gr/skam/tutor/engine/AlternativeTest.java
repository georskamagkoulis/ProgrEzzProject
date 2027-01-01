package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Alternative timetables worked out on paper. The teacher offers Tuesday 16:00-21:00; three
 * students of Galatsi take one lesson of Ancient Greek alone (60 minutes), each with three
 * one-hour choices:
 *
 * <pre>
 *            1st    2nd    3rd
 * student 1  16:00  19:00  18:00
 * student 2  17:00  20:00  16:00
 * student 3  18:00  16:00  17:00
 * </pre>
 *
 * <p>The best timetable gives everyone their first choice. With three lessons, all three must
 * move in an alternative: the cheapest is everyone's second choice, then everyone's third;
 * there is no fourth.
 */
class AlternativeTest {

    private static final long ANCIENT_GREEK = 10L;
    private static final long GALATSI = 1L;
    private static final List<WeekWindow> TUESDAY_EVENING = List.of(tue(16, 21));

    private final Scheduler scheduler = new CpSatScheduler();

    private static WeekWindow tue(int startHour, int endHour) {
        return new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(startHour, 0),
                LocalTime.of(endHour, 0));
    }

    private static Learner alone(long id, int... choiceHours) {
        List<WeekWindow> choices = Arrays.stream(choiceHours)
                .mapToObj(hour -> tue(hour, hour + 1))
                .toList();
        return new Learner(id, "LYK_A", false, GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE)), choices);
    }

    private static Learner learner(long id, String cohort, GroupChoice grouping,
            WeekWindow... choices) {
        return new Learner(id, cohort, "LYK_C".equals(cohort), GALATSI,
                List.of(new Course(ANCIENT_GREEK, 1, grouping)), List.of(choices));
    }

    private static WeekWindow tue(String start, String end) {
        return new WeekWindow(DayOfWeek.TUESDAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static ScheduleProblem problem(Learner... learners) {
        return new ScheduleProblem(TUESDAY_EVENING, List.of(60, 90, 120), List.of(learners),
                new TravelMatrix(List.of()));
    }

    private static ScheduleProblem threeStudents() {
        return problem(alone(1, 16, 19, 18), alone(2, 17, 20, 16), alone(3, 18, 16, 17));
    }

    private static void assertStarts(Schedule schedule, int first, int second, int third) {
        assertThat(schedule.lessons())
                .extracting(lesson -> lesson.seats().getFirst().learnerId(),
                        lesson -> lesson.time().start().getHour())
                .containsExactlyInAnyOrder(tuple(1L, first), tuple(2L, second),
                        tuple(3L, third));
    }

    @Test
    void theFirstAlternativeMovesEveryLessonToTheNextCheapestChoices() {
        Schedule best = scheduler.schedule(threeStudents());
        assertStarts(best, 16, 17, 18);

        Schedule alternative = scheduler.alternative(threeStudents(), List.of(best))
                .orElseThrow();

        assertStarts(alternative, 19, 20, 16);
        assertThat(alternative.unplaced()).isEmpty();
        assertThat(alternative.score()).isEqualTo(new Score(0, 0, 3, 0, 0));
        assertThat(alternative.provenBest()).isTrue();
    }

    @Test
    void theSecondAlternativeDiffersFromTheBestAndTheFirst() {
        Schedule best = scheduler.schedule(threeStudents());
        Schedule first = scheduler.alternative(threeStudents(), List.of(best)).orElseThrow();

        Schedule second = scheduler.alternative(threeStudents(), List.of(best, first))
                .orElseThrow();

        assertStarts(second, 18, 16, 17);
        assertThat(second.score()).isEqualTo(new Score(0, 0, 6, 0, 0));
    }

    @Test
    void noAlternativeWhenEveryChoiceIsUsedUp() {
        Schedule best = scheduler.schedule(threeStudents());
        Schedule first = scheduler.alternative(threeStudents(), List.of(best)).orElseThrow();
        Schedule second = scheduler.alternative(threeStudents(), List.of(best, first))
                .orElseThrow();

        assertThat(scheduler.alternative(threeStudents(), List.of(best, first, second)))
                .isEmpty();
    }

    /** Moving the only lesson would leave the student out: never fewer lessons. */
    @Test
    void noAlternativeThatPlacesFewerLessons() {
        ScheduleProblem oneChoiceEach = problem(alone(1, 16), alone(2, 17));
        Schedule best = scheduler.schedule(oneChoiceEach);
        assertThat(best.lessons()).hasSize(2);

        assertThat(scheduler.alternative(oneChoiceEach, List.of(best))).isEmpty();
    }

    /** One student moves and two keep their time: too few moves for an alternative. */
    @Test
    void movingOneLessonOfThreeIsNotEnough() {
        ScheduleProblem oneFlexible = problem(alone(1, 16, 19), alone(2, 17), alone(3, 18));

        Schedule best = scheduler.schedule(oneFlexible);

        assertThat(scheduler.alternative(oneFlexible, List.of(best))).isEmpty();
    }

    @Test
    void aTimetableWhoseStudentsAllLeftLeavesNothingToDifferFrom() {
        Seat gone = new Seat(99L, 1);
        PlacedLesson ofAStudentWhoLeft = new PlacedLesson(ANCIENT_GREEK, tue(16, 17), 99L,
                GALATSI, List.of(gone));
        Schedule earlier = new Schedule(List.of(ofAStudentWhoLeft), List.of(),
                new Score(0, 0, 0, 0, 0), true, List.of());

        // Nothing left to differ from.
        assertThat(scheduler.alternative(threeStudents(), List.of(earlier))).isEmpty();
    }

    /**
     * A pair at 16:00-17:30 (the only choice of student 1; student 2 can also do 19:00-20:30)
     * and student 3 at 18:00 (or 17:00). Both lessons must move, and the pair cannot move
     * whole. So student 3 goes to 17:00, student 2 alone to the evening, and student 1 keeps
     * 16:00 alone: 16:30 would overlap student 3. The pair lesson moved though student 1 kept
     * its time; were one student keeping it enough to stay, there would be no alternative.
     */
    @Test
    void aGroupLessonStaysOnlyIfAllItsStudentsKeepTheirTime() {
        ScheduleProblem pairAndOne = problem(
                learner(1, "LYK_A", GroupChoice.GROUP, tue("16:00", "17:30")),
                learner(2, "LYK_A", GroupChoice.GROUP, tue("16:00", "17:30"),
                        tue("19:00", "20:30")),
                alone(3, 18, 17));
        Schedule best = scheduler.schedule(pairAndOne);
        assertThat(best.lessons()).extracting(lesson -> lesson.seats().size())
                .containsExactly(2, 1);

        Schedule alternative = scheduler.alternative(pairAndOne, List.of(best)).orElseThrow();

        assertThat(alternative.lessons())
                .extracting(lesson -> lesson.seats().getFirst().learnerId(),
                        lesson -> lesson.time().start())
                .contains(tuple(1L, LocalTime.of(16, 0)), tuple(3L, LocalTime.of(17, 0)));
        assertThat(alternative.lessons()).hasSize(3)
                .allMatch(lesson -> lesson.seats().size() == 1);
    }

    /**
     * Three students of a group fill 16:00-18:00, their only choice and the only offered
     * hours; an exam-year student wants 16:30-17:30 as a second choice. The best places the
     * group: the exam-year lesson costs as much placement (three times one, against three) and
     * more preference. Any other timetable places fewer lessons; the exam-year lesson alone,
     * though as costly in placement, places two fewer. So there is no alternative.
     */
    @Test
    void anExamYearLessonCannotTakeThePlaceOfThreeOthers() {
        WeekWindow afternoon = tue("16:00", "18:00");
        ScheduleProblem problem = new ScheduleProblem(List.of(afternoon), List.of(60, 90, 120),
                List.of(learner(1, "LYK_A", GroupChoice.GROUP, afternoon),
                        learner(2, "LYK_A", GroupChoice.GROUP, afternoon),
                        learner(3, "LYK_A", GroupChoice.GROUP, afternoon),
                        learner(4, "LYK_C", GroupChoice.ALONE, tue("20:00", "21:00"),
                                tue("16:30", "17:30"))),
                new TravelMatrix(List.of()));
        Schedule best = scheduler.schedule(problem);
        assertThat(best.lessons()).singleElement()
                .extracting(lesson -> lesson.seats().size())
                .isEqualTo(3);

        assertThat(scheduler.alternative(problem, List.of(best))).isEmpty();
    }

    /** Student 99 shared student 1's lesson and then left: student 1 still has to move. */
    private static Schedule withAStudentWhoLeftInLessonOfStudentOne(Schedule best) {
        List<PlacedLesson> lessons = best.lessons().stream()
                .map(lesson -> lesson.seats().getFirst().learnerId() == 1L
                        ? new PlacedLesson(lesson.subjectId(), lesson.time(),
                                lesson.hostLearnerId(), lesson.regionId(),
                                List.of(lesson.seats().getFirst(), new Seat(99L, 1)))
                        : lesson)
                .toList();
        return new Schedule(lessons, List.of(), best.score(), true, List.of());
    }

    @Test
    void studentsWhoLeftAreLeftOutOfTheComparison() {
        Schedule best = scheduler.schedule(threeStudents());
        Schedule earlier = withAStudentWhoLeftInLessonOfStudentOne(best);

        assertStarts(scheduler.alternative(threeStudents(), List.of(earlier)).orElseThrow(),
                19, 20, 16);
    }

    @Test
    void noAlternativeWhenTheWorkLimitEndsFirst() {
        Scheduler noWorkForAlternatives = new CpSatScheduler(3.0, 0.0, 30.0, 1, 100_000);
        Schedule best = noWorkForAlternatives.schedule(threeStudents());

        assertThat(noWorkForAlternatives.alternative(threeStudents(), List.of(best))).isEmpty();
    }

    @Test
    void theSameProblemGivesTheSameAlternativeEveryTime() {
        Schedule best = scheduler.schedule(threeStudents());

        assertThat(scheduler.alternative(threeStudents(), List.of(best)))
                .isEqualTo(scheduler.alternative(threeStudents(), List.of(best)));
    }

    @Test
    void anAlternativeNeedsAnEarlierTimetable() {
        assertThatThrownBy(() -> scheduler.alternative(threeStudents(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aQuarterOfTheLessonsAndAtLeastThreeMustMove() {
        assertThat(List.of(0, 1, 2, 3, 12, 13, 40))
                .map(DifferentLessons::mustMove)
                .containsExactly(0, 1, 2, 3, 3, 4, 10);
    }
}
