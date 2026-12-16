package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The solver's limits. They are counted in deterministic work, not seconds, so the same limit
 * stops the solver at the same point on every machine and these results never change.
 *
 * <p>The problem: thirty alike students of one grade and two regions, all free on a Tuesday
 * evening of seven hours, with lessons of 60, 90 and 120 minutes for one, two and three
 * students. At most three groups of three and one student alone fit: ten students, so twenty
 * lessons are missing in the best timetable.
 */
class CpSatSchedulerLimitsTest {

    private static final long BEST_PLACEMENT_COST = 20;
    private static final double GENEROUS_SECONDS = 60.0;

    private static ScheduleProblem crowdedEvening() {
        WeekWindow evening = new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(15, 0),
                LocalTime.of(22, 0));
        List<Learner> learners = LongStream.rangeClosed(1, 30)
                .mapToObj(id -> new Learner(id, "LYK_B", false, 1 + id % 2,
                        List.of(new Course(10L, 1, GroupChoice.EITHER)), List.of(evening)))
                .toList();
        TravelMatrix travel = new TravelMatrix(List.of(new RegionTrip(1L, 2L, 10)));
        return new ScheduleProblem(List.of(evening), List.of(60, 90, 120), learners, travel);
    }

    /**
     * Guards the solver's settings: with presolve probing on (the default), this model spent
     * the whole budget in presolve and the solver returned nothing at all.
     */
    @Test
    void theProductionLimitsProveTheBestTimetableOfACrowdedEvening() {
        Schedule schedule = new CpSatScheduler().schedule(crowdedEvening());

        assertThat(schedule.score().placementCost()).isEqualTo(BEST_PLACEMENT_COST);
        assertThat(schedule.provenBest()).isTrue();
    }

    @Test
    void stoppingEarlyReturnsATimetableThatIsNotProvenBest() {
        Schedule schedule = new CpSatScheduler(0.3, GENEROUS_SECONDS).schedule(crowdedEvening());

        assertThat(schedule.provenBest()).isFalse();
        assertThat(schedule.lessons()).isNotEmpty();
        assertThat(schedule.score().placementCost()).isGreaterThanOrEqualTo(BEST_PLACEMENT_COST);
    }

    @Test
    void noWorkAtAllFindsNoTimetable() {
        CpSatScheduler idle = new CpSatScheduler(0.0, GENEROUS_SECONDS);

        assertThatThrownBy(() -> idle.schedule(crowdedEvening()))
                .isInstanceOf(NoScheduleFoundException.class)
                .hasMessageContaining("UNKNOWN");
    }
}
