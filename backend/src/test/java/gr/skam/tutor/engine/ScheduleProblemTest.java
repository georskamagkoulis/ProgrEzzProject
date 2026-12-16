package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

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
}
