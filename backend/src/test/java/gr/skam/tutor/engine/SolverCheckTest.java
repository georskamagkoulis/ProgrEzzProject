package gr.skam.tutor.engine;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real OR-Tools native solver, without Spring. If this fails on a new machine or in
 * CI, the problem is the native libraries, not our code.
 */
class SolverCheckTest {

    @Test
    void cpSatSolvesModelWithKnownSolution() {
        boolean works = SolverCheck.solverWorks();

        assertThat(works).isTrue();
    }

    @Test
    void canRunRepeatedly() {
        SolverCheck.solverWorks();

        boolean secondRun = SolverCheck.solverWorks();

        assertThat(secondRun).isTrue();
    }
}
