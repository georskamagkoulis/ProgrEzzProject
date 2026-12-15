package gr.skam.tutor.engine;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real OR-Tools native solver, without Spring. If this fails on a new machine or in
 * CI, the problem is the native libraries, not our code.
 */
class SolverCheckTest {

    private final SolverProbe check = new SolverCheck();

    @Test
    void cpSatSolvesModelWithKnownSolution() {
        boolean works = check.solverWorks();

        assertThat(works).isTrue();
    }

    @Test
    void canRunRepeatedly() {
        check.solverWorks();

        boolean secondRun = check.solverWorks();

        assertThat(secondRun).isTrue();
    }
}
