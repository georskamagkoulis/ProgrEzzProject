package gr.skam.tutor.config;

import java.util.Objects;

import gr.skam.tutor.engine.SolverProbe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;

/**
 * Reports the scheduling solver in {@code /actuator/health} under the name {@code solver}.
 *
 * <p>The solver belongs to the readiness group (see {@code application.properties}): if
 * OR-Tools cannot run, the host should stop sending traffic, not restart the process, which
 * would not fix a missing native library. Any exception from the probe becomes {@code DOWN}
 * and is logged at WARN by {@link AbstractHealthIndicator}; the reason never reaches the
 * anonymous caller, because health details are hidden.
 */
@Component
class SolverHealthIndicator extends AbstractHealthIndicator {

    private static final Logger LOG = LoggerFactory.getLogger(SolverHealthIndicator.class);

    private final SolverProbe probe;

    SolverHealthIndicator(SolverProbe probe) {
        super("Solver health check failed");
        this.probe = Objects.requireNonNull(probe, "probe");
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        if (solverWorks()) {
            builder.up();
        } else {
            LOG.warn("Solver ran but gave a wrong answer or timed out on the test model");
            builder.down();
        }
    }

    private boolean solverWorks() {
        try {
            return probe.solverWorks();
        } catch (UnsatisfiedLinkError e) {
            // AbstractHealthIndicator only catches exceptions, and this is an Error. Wrapping
            // it keeps its message, which names the native library that failed to load.
            throw new IllegalStateException("OR-Tools native libraries could not be loaded", e);
        }
    }
}
