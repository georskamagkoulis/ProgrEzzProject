package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import com.google.ortools.Loader;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rules that the solver could satisfy by chance in {@code CpSatSchedulerTest}, forced here.
 * Every student takes one lesson a week of subject 10 on Tuesday 16:00-17:00.
 */
class TimetableRulesTest {

    private static final long SUBJECT = 10L;
    private static final WeekWindow ONE_HOUR = new WeekWindow(DayOfWeek.TUESDAY,
            LocalTime.of(16, 0), LocalTime.of(17, 0));
    private static final TravelMatrix THREE_REGIONS = new TravelMatrix(List.of(
            new RegionTrip(1L, 2L, 10), new RegionTrip(1L, 3L, 10), new RegionTrip(2L, 3L, 10)));

    private static Learner learner(long id, String cohort, long regionId) {
        return new Learner(id, cohort, "LYK_C".equals(cohort), regionId,
                List.of(new Course(SUBJECT, 1, GroupChoice.EITHER)), List.of(ONE_HOUR));
    }

    /**
     * Students 1, 2 and 3 live in regions 1, 2 and 3. A pair at the home of region 3 is a
     * candidate, but only with student 3 in it: forcing students 1 and 2 there must fail.
     */
    @Test
    void aGroupNeverMeetsInARegionWhereNoneOfItsMembersLives() {
        assertThat(solvePairAtRegionThree(1L, 2L)).isEqualTo(CpSolverStatus.INFEASIBLE);
        assertThat(solvePairAtRegionThree(1L, 3L)).isEqualTo(CpSolverStatus.OPTIMAL);
    }

    /**
     * Decision Γ as built today: an exam-year student's missing lesson counts three, so it
     * gives way to four lessons of another grade. One hour fits either the exam-year student
     * alone (four missing, cost 4) or the other four together (one missing, cost 3).
     */
    @Test
    void anExamYearLessonCountsThreeAndGivesWayToFourOthers() {
        ScheduleProblem problem = new ScheduleProblem(List.of(ONE_HOUR), List.of(60, 60, 60, 60),
                List.of(learner(1L, "LYK_C", 1L), learner(2L, "LYK_B", 1L),
                        learner(3L, "LYK_B", 1L), learner(4L, "LYK_B", 2L),
                        learner(5L, "LYK_B", 2L)),
                THREE_REGIONS);

        Schedule schedule = new CpSatScheduler().schedule(problem);

        assertThat(schedule.unplaced()).containsExactly(new UnplacedLesson(1L, SUBJECT, 1));
        assertThat(schedule.score().placementCost()).isEqualTo(3);
    }

    private static CpSolverStatus solvePairAtRegionThree(long one, long other) {
        Loader.loadNativeLibraries();
        ScheduleProblem problem = new ScheduleProblem(List.of(ONE_HOUR), List.of(60, 60),
                List.of(learner(1L, "LYK_B", 1L), learner(2L, "LYK_B", 2L),
                        learner(3L, "LYK_B", 3L)),
                THREE_REGIONS);
        CpModel model = new CpModel();
        TimetableModel timetable = new TimetableModel(problem,
                LessonOptions.within(problem, List.of(), 1_000).candidates(), model);
        TimetableModel.Option pair = timetable.options().stream()
                .filter(option -> option.candidate().groupSize() == 2)
                .filter(option -> option.candidate().regionId() == 3L)
                .findFirst()
                .orElseThrow();
        model.addEquality(pair.happens(), 1);
        model.addEquality(pair.seats().get(one), 1);
        model.addEquality(pair.seats().get(other), 1);
        return new CpSolver().solve(model);
    }
}
