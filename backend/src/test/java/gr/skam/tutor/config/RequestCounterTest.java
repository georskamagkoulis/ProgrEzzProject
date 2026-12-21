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
    private static final String NEWCOMER = "newcomer";
    private static final Duration HOUR = Duration.ofHours(1);

    private final RequestCounter counter = new RequestCounter(
            Clock.fixed(Instant.parse("2026-09-07T08:00:00Z"), ZoneOffset.UTC));

    /** Filling the memory on purpose must not clear the limits of the others. */
    @Test
    void whenTheMemoryIsFullEveryoneCountedStaysAndNewcomersWait() {
        counter.count(ANYONE, 1, HOUR);
        for (int i = 1; i < RequestCounter.MAX_KEYS; i++) {
            counter.count("address " + i, 1, HOUR);
        }

        assertThat(counter.count(ANYONE, 1, HOUR)).contains(HOUR);
        assertThat(counter.count("address 1", 1, HOUR)).contains(HOUR);
        assertThat(counter.count(NEWCOMER, 1, HOUR)).contains(RequestCounter.FULL_WAIT);
    }

    @Test
    void periodsThatHaveEndedMakeRoom() {
        for (int i = 0; i < RequestCounter.MAX_KEYS; i++) {
            counter.count("address " + i, 1, Duration.ZERO);
        }

        assertThat(counter.count(NEWCOMER, 1, HOUR)).isEmpty();
        assertThat(counter.count(NEWCOMER, 1, HOUR)).contains(HOUR);
    }
}
