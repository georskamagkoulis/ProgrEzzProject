package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The teacher's travel: the rule that a trip fits between two lessons, and the last weight.
 * The teacher offers Tuesday and Thursday 16:00-21:00; every student takes one lesson a week
 * of 60 minutes alone or 90 for two; Galatsi and Patisia are 15 minutes apart, Kypseli 30 from
 * both.
 */
class TravelRoutesTest {

    private static final long GALATSI = 1L;
    private static final long PATISIA = 2L;
    private static final long KYPSELI = 3L;

    private static WeekWindow at(DayOfWeek day, String start, String end) {
        return new WeekWindow(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static WeekWindow tue(String start, String end) {
        return at(DayOfWeek.TUESDAY, start, end);
    }

    private static Learner student(long id, long regionId, GroupChoice grouping,
            WeekWindow... preferences) {
        return new Learner(id, "LYK_B", false, regionId,
                List.of(new Course(10L, 1, grouping)), Arrays.asList(preferences));
    }

    private static Learner alone(long id, long regionId, WeekWindow... preferences) {
        return student(id, regionId, GroupChoice.ALONE, preferences);
    }

    private static Schedule solve(Learner... learners) {
        List<WeekWindow> offered = List.of(tue("16:00", "21:00"),
                at(DayOfWeek.THURSDAY, "16:00", "21:00"));
        TravelMatrix travel = new TravelMatrix(List.of(new RegionTrip(GALATSI, PATISIA, 15),
                new RegionTrip(GALATSI, KYPSELI, 30), new RegionTrip(PATISIA, KYPSELI, 30)));
        return new CpSatScheduler().schedule(
                new ScheduleProblem(offered, List.of(60, 90), List.of(learners), travel));
    }

    private static List<Long> regionsInOrder(Schedule schedule) {
        return schedule.lessons().stream().map(PlacedLesson::regionId).toList();
    }

    @Test
    void lessonsInTwoRegionsCannotFollowWithNoTimeForTheTrip() {
        // 17:00 in Galatsi, then 17:00 in Patisia: one of the two must stay out.
        Schedule schedule = solve(
                alone(1, GALATSI, tue("16:00", "17:00")),
                alone(2, PATISIA, tue("17:00", "18:00")));

        assertThat(schedule.lessons()).hasSize(1);
        assertThat(schedule.score().placementCost()).isEqualTo(1);
    }

    @Test
    void lessonsInOneRegionMayFollowWithNoGap() {
        Schedule schedule = solve(
                alone(1, GALATSI, tue("16:00", "17:00")),
                alone(2, GALATSI, tue("17:00", "18:00")));

        assertThat(schedule.lessons()).hasSize(2);
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 0));
    }

    @Test
    void theRouteVisitsEachRegionOnceWhenTheOrderIsFree() {
        // Any order is everyone's first choice. Patisia in the middle would mean two trips;
        // first or last, one.
        Schedule schedule = solve(
                alone(1, GALATSI, tue("16:00", "21:00")),
                alone(2, PATISIA, tue("16:00", "21:00")),
                alone(3, GALATSI, tue("16:00", "21:00")));

        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 15));
        assertThat(regionsInOrder(schedule))
                .isIn(List.of(GALATSI, GALATSI, PATISIA), List.of(PATISIA, GALATSI, GALATSI));
    }

    @Test
    void lessTravelNeverCostsAPreference() {
        // Student 3 at the second choice, 17:00 in Galatsi next to student 1, would save a trip
        // (15 minutes instead of 30) at the price of a second choice: the order of weights
        // keeps the first choice, 20:00.
        Schedule schedule = solve(
                alone(1, GALATSI, tue("16:00", "17:00")),
                alone(2, PATISIA, tue("18:30", "19:30")),
                alone(3, GALATSI, tue("20:00", "21:00"), tue("17:00", "18:00")));

        assertThat(schedule.lessons()).extracting(PlacedLesson::time).containsExactly(
                tue("16:00", "17:00"), tue("18:30", "19:30"), tue("20:00", "21:00"));
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 30));
    }

    @Test
    void aGapExactlyAsLongAsTheTripIsEnough() {
        // Galatsi to Kypseli takes 30 minutes; 17:00 to 17:30 is just enough.
        Schedule schedule = solve(
                alone(1, GALATSI, tue("16:00", "17:00")),
                alone(2, KYPSELI, tue("17:30", "18:30")));

        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 30));
    }

    @Test
    void theTripRuleMayCostAPreference() {
        // Student 2's first choice, 17:00 in Patisia, leaves no time to come from Galatsi:
        // the rule is hard, so student 2 gets the second choice, 18:00.
        Schedule schedule = solve(
                alone(1, GALATSI, tue("16:00", "17:00")),
                alone(2, PATISIA, tue("17:00", "18:00"), tue("18:00", "19:00")));

        assertThat(schedule.lessons()).extracting(PlacedLesson::time)
                .containsExactly(tue("16:00", "17:00"), tue("18:00", "19:00"));
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 1, 15));
    }

    @Test
    void aGroupLessonIsOnTheRouteAtItsHostsHome() {
        // The pair from Galatsi and Patisia ends at 17:30, when student 3 starts in Patisia:
        // only a pair held in Patisia leaves no trip to make, so that is where it meets.
        Schedule schedule = solve(
                student(1, GALATSI, GroupChoice.GROUP, tue("16:00", "17:30")),
                student(2, PATISIA, GroupChoice.GROUP, tue("16:00", "17:30")),
                alone(3, PATISIA, tue("17:30", "18:30")));

        assertThat(schedule.lessons())
                .extracting(PlacedLesson::time, PlacedLesson::hostLearnerId, PlacedLesson::regionId)
                .containsExactly(tuple(tue("16:00", "17:30"), 2L, PATISIA),
                        tuple(tue("17:30", "18:30"), 3L, PATISIA));
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 0));
    }

    @Test
    void eachDayIsItsOwnRoute() {
        // Galatsi on Tuesday and Patisia on Thursday: the teacher never travels between them.
        Schedule schedule = solve(
                alone(1, GALATSI, tue("16:00", "17:00")),
                alone(2, PATISIA, at(DayOfWeek.THURSDAY, "16:00", "17:00")));

        assertThat(schedule.lessons()).hasSize(2);
        assertThat(schedule.score().travelMinutes()).isZero();
    }
}
