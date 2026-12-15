package gr.skam.tutor.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks every outcome of the solver health check with fake probes, without Spring and
 * without OR-Tools, so that the failure paths run even on a machine where the solver works.
 */
class SolverHealthIndicatorTest {

    @Test
    void upWhenSolverWorks() {
        SolverHealthIndicator indicator = new SolverHealthIndicator(() -> true);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void downWhenSolverGivesWrongAnswer() {
        SolverHealthIndicator indicator = new SolverHealthIndicator(() -> false);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void downWhenNativeLibrariesAreMissing() {
        SolverHealthIndicator indicator =
                new SolverHealthIndicator(SolverHealthIndicatorTest::missingLibraries);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void downWhenNativeLibrariesCannotBeExtracted() {
        SolverHealthIndicator indicator =
                new SolverHealthIndicator(SolverHealthIndicatorTest::readOnlyTempFolder);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    }

    /** Fails like the OR-Tools loader when the platform has no matching native library. */
    private static boolean missingLibraries() {
        throw new UnsatisfiedLinkError("no jniortools in java.library.path");
    }

    /** Fails like the OR-Tools loader when it cannot write the libraries to disk. */
    private static boolean readOnlyTempFolder() {
        throw new IllegalStateException("read-only temporary folder");
    }
}
