package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The solver's limits. They are counted in deterministic work, not seconds, so the same
 * limit stops the solver at the same point on any machine of the same platform, and these
 * results stay the same as long as the model and the OR-Tools version do.
 *
 * <p>The crowded evening: thirty alike students of one grade and two regions, all free on a
 * Tuesday evening of seven hours, with lessons of 60, 90 and 120 minutes for one, two and
 * three students. At most three groups of three and one student alone fit: ten students, so
 * twenty lessons are missing in the best timetable.
 */
class CpSatSchedulerLimitsTest {

    private static final long BEST_PLACEMENT_COST = 20;
    private static final double GENEROUS_SECONDS = 60.0;
    private static final long NO_SIZE_LIMIT = Long.MAX_VALUE;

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

    /**
     * One worker on the forty-student week (with its tutoring school on the route): it finds
     * a first timetable within these units of work but does not prove even the first weight.
     * The exact counts depend on the model, so they are not asserted. The crowded evening
     * cannot serve here: there the first timetable the solver finds is already proven best.
     */
    @Test
    void stoppingEarlyReturnsATimetableThatIsNotProvenBest() {
        Schedule schedule = new CpSatScheduler(3.0, 1.0, GENEROUS_SECONDS, 1, NO_SIZE_LIMIT)
                .schedule(WeekOfFortyStudents.problem());

        assertThat(schedule.provenBest()).isFalse();
        assertThat(schedule.lessons()).isNotEmpty();
    }

    @Test
    void noWorkAtAllFindsNoTimetable() {
        CpSatScheduler idle = new CpSatScheduler(0.0, 0.0, GENEROUS_SECONDS, 1,
                NO_SIZE_LIMIT);

        assertThatThrownBy(() -> idle.schedule(crowdedEvening()))
                .isInstanceOf(NoScheduleFoundException.class)
                .hasMessageContaining("UNKNOWN");
    }
}
