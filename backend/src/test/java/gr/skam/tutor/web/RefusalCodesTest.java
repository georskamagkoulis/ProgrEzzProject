package gr.skam.tutor.web;

import java.time.Duration;
import java.util.List;

import gr.skam.tutor.exception.SolverBusyException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

/** Every refusal the handler catches has its code, so the app always has a message to show. */
class RefusalCodesTest {

    @Test
    void theHandlersRefusalsAndTheirCodesAreTheSameList() throws NoSuchMethodException {
        ExceptionHandler handled = ApiErrors.class
                .getDeclaredMethod("refused", RuntimeException.class)
                .getAnnotation(ExceptionHandler.class);

        assertThat(List.of(handled.value()))
                .containsExactlyInAnyOrderElementsOf(ApiErrors.REFUSALS.keySet());
    }

    /** Through Spring, which must ask BusyAnswers first: ApiErrors would make it a 500. */
    @Test
    void aBusySolverSaysWhenToTryAgain() {
        MockMvcTester mvc = MockMvcTester.of(List.of(new BusyController()),
                builder -> builder.setControllerAdvice(
                        new ApiErrors(), new BusyAnswers()).build());

        assertThat(mvc.get().uri("/busy")).hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasHeader(HttpHeaders.RETRY_AFTER, "5")
                .bodyText().contains(ErrorCode.TOO_MANY_REQUESTS.name());
    }

    /** Refuses as the service does while the solver is busy. */
    @RestController
    static class BusyController {

        @GetMapping("/busy")
        void refuse() {
            throw new SolverBusyException(1L, Duration.ofSeconds(5));
        }
    }
}
