package gr.skam.tutor.config;

import gr.skam.tutor.engine.SolverCheck;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Reports the scheduling solver in {@code /actuator/health} under the name {@code solver}.
 *
 * <p>The overall health status is the worst of all indicators, so if OR-Tools cannot run on
 * the server the whole API reports {@code DOWN} and the host can alert us before a teacher
 * presses "make timetable". Stateless, so safe to share as a singleton bean across requests.
 */
@Component
class SolverHealthIndicator implements HealthIndicator {

    @Override
    public Health health() {
        try {
            if (SolverCheck.solverWorks()) {
                return Health.up().build();
            }
            return Health.down().withDetail("reason", "wrong answer to the test model").build();
        } catch (UnsatisfiedLinkError e) {
            // The error, not the exception type alone, says which native library is missing.
            return Health.down(new IllegalStateException("OR-Tools native libraries", e))
                    .build();
        }
    }
}
