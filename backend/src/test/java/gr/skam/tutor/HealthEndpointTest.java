package gr.skam.tutor;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the whole application context and calls the health endpoint. Passing proves that
 * the context loads and that every health indicator, the solver one included, is UP.
 */
@SpringBootTest
@AutoConfigureMockMvc
class HealthEndpointTest {

    private final MockMvcTester mvc;

    HealthEndpointTest(MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void healthIsUp() {
        var result = mvc.get().uri("/actuator/health").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("UP");
    }

    @Test
    void readinessIsUp() {
        var result = mvc.get().uri("/actuator/health/readiness").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("UP");
    }

    @Test
    void livenessIsUp() {
        var result = mvc.get().uri("/actuator/health/liveness").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
    }

    @Test
    void healthHidesIndicatorDetails() {
        var result = mvc.get().uri("/actuator/health").exchange();

        assertThat(result).bodyJson().doesNotHavePath("$.components");
    }
}
