package gr.skam.tutor.web;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.ExceptionHandler;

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
}
