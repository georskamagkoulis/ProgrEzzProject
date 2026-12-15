package gr.skam.tutor;

import gr.skam.tutor.engine.SolverProbe;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the application with a solver that always fails, to check what the host sees:
 * stop sending traffic (readiness DOWN), but do not restart the process (liveness UP).
 */
@SpringBootTest
@AutoConfigureMockMvc
class SolverDownHealthTest {

    // Replaces the real SolverProbe bean with the one returned by failingProbe() below.
    @TestBean(methodName = "failingProbe")
    private SolverProbe solverProbe;

    private final MockMvcTester mvc;

    SolverDownHealthTest(MockMvcTester mvc) {
        this.mvc = mvc;
    }

    static SolverProbe failingProbe() {
        return () -> false;
    }

    @Test
    void readinessIsDownWhenSolverFails() {
        var result = mvc.get().uri("/actuator/health/readiness").exchange();

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void livenessStaysUpWhenSolverFails() {
        var result = mvc.get().uri("/actuator/health/liveness").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
    }

    @Test
    void overallHealthIsDownWhenSolverFails() {
        var result = mvc.get().uri("/actuator/health").exchange();

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
