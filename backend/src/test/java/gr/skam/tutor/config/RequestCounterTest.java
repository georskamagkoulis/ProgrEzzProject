package gr.skam.tutor.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The memory of the counter; what it refuses is tested over HTTP. */
class RequestCounterTest {

    private static final String ANYONE = "anyone";
    private static final Duration HOUR = Duration.ofHours(1);

    private final RequestCounter counter = new RequestCounter(
            Clock.fixed(Instant.parse("2026-09-07T08:00:00Z"), ZoneOffset.UTC));

    @Test
    void itForgetsEveryoneBeforeItRunsOutOfMemory() {
        counter.count(ANYONE, 1, HOUR);
        assertThat(counter.count(ANYONE, 1, HOUR)).contains(HOUR);

        for (int i = 0; i < RequestCounter.MAX_KEYS; i++) {
            counter.count("address " + i, 1, HOUR);
        }

        assertThat(counter.count(ANYONE, 1, HOUR)).isEmpty();
    }
}
