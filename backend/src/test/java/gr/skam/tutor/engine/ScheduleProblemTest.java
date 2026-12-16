package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The engine's own checks on its input: bad data must fail loudly, never give a timetable. */
class ScheduleProblemTest {

    private static final long GALATSI = 1L;
    private static final long PATISIA = 2L;
    private static final long KYPSELI = 3L;
    private static final List<WeekWindow> TUESDAY = List.of(new WeekWindow(DayOfWeek.TUESDAY,
            LocalTime.of(16, 0), LocalTime.of(21, 0)));

    private static Learner learner(long id, long regionId) {
        return new Learner(id, "LYK_C", true, regionId,
                List.of(new Course(10L, 1, GroupChoice.EITHER)), TUESDAY);
    }

    private static ScheduleProblem problem(List<Integer> minutes, List<Learner> learners,
            RegionTrip... trips) {
        return new ScheduleProblem(TUESDAY, minutes, learners,
                new TravelMatrix(List.of(trips)));
    }

    @Test
    void lessonLengthsAreLookedUpByGroupSize() {
        ScheduleProblem problem = problem(List.of(60, 90, 120), List.of(learner(1, GALATSI)));

        assertThat(problem.maxGroupSize()).isEqualTo(3);
        assertThat(problem.lessonMinutes(1)).isEqualTo(60);
        assertThat(problem.lessonMinutes(3)).isEqualTo(120);
        assertThatThrownBy(() -> problem.lessonMinutes(4))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> problem.lessonMinutes(0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lessonLengthsMustExistAndBeWholeSlots() {
        List<Learner> one = List.of(learner(1, GALATSI));

        assertThatThrownBy(() -> problem(List.of(), one))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> problem(List.of(50), one))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> problem(List.of(0), one))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void studentIdsMustBeUnique() {
        List<Learner> twins = List.of(learner(1, GALATSI), learner(1, GALATSI));

        assertThatThrownBy(() -> problem(List.of(60), twins))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void everyPairOfStudentRegionsNeedsATravelTime() {
        List<Learner> threeRegions = List.of(learner(1, GALATSI), learner(2, PATISIA),
                learner(3, KYPSELI));
        RegionTrip galatsiPatisia = new RegionTrip(GALATSI, PATISIA, 15);
        RegionTrip patisiaKypseli = new RegionTrip(PATISIA, KYPSELI, 10);

        assertThatThrownBy(() -> problem(List.of(60), threeRegions, galatsiPatisia,
                patisiaKypseli)).isInstanceOf(IllegalArgumentException.class);
        assertThat(problem(List.of(60), threeRegions, galatsiPatisia, patisiaKypseli,
                new RegionTrip(KYPSELI, GALATSI, 20)).learners()).hasSize(3);
    }

    @Test
    void theSchoolsRegionNeedsATravelTimeToEveryStudentsRegion() {
        School inKypseli = new School(KYPSELI, List.of(new WeekWindow(DayOfWeek.TUESDAY,
                LocalTime.of(18, 0), LocalTime.of(19, 0))));
        TravelMatrix galatsiPatisiaOnly =
                new TravelMatrix(List.of(new RegionTrip(GALATSI, PATISIA, 15)));

        assertThatThrownBy(() -> new ScheduleProblem(TUESDAY, List.of(60),
                List.of(learner(1, GALATSI)), galatsiPatisiaOnly, Optional.of(inKypseli)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("missing travel time");
        assertThatThrownBy(() -> new School(KYPSELI, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void schoolHoursMayNotOverlapEachOtherOrTheOfferedHours() {
        WeekWindow fiveToSeven = new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(17, 0),
                LocalTime.of(19, 0));
        WeekWindow sevenToEight = new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(19, 0),
                LocalTime.of(20, 0));
        WeekWindow halfPastSix = new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(18, 30),
                LocalTime.of(20, 0));

        assertThat(new School(GALATSI, List.of(fiveToSeven, sevenToEight)).hours()).hasSize(2);
        assertThatThrownBy(() -> new School(GALATSI, List.of(fiveToSeven, halfPastSix)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("overlapping school hours");
        // TUESDAY is offered from 16:00 to 21:00.
        School inTheOfferedHours = new School(GALATSI, List.of(fiveToSeven));
        assertThatThrownBy(() -> new ScheduleProblem(TUESDAY, List.of(60),
                List.of(learner(1, GALATSI)), new TravelMatrix(List.of()),
                Optional.of(inTheOfferedHours)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("overlap offered hours");
    }
}
