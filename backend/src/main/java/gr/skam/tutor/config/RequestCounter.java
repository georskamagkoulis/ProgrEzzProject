package gr.skam.tutor.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts requests per key in periods that start with the first one. In memory only: addresses
 * of people are never stored, and a restart forgets them. With a second server, each would
 * count its own.
 */
final class RequestCounter {

    // Visible for testing.
    /** About 10 MB at most, however many addresses an attacker has. */
    static final int MAX_KEYS = 50_000;

    private final Map<String, Period> periods = new ConcurrentHashMap<>();
    private final Clock clock;

    RequestCounter(Clock clock) {
        this.clock = clock;
    }

    /** The requests of one key since the first. */
    private record Period(Instant end, int requests) {
    }

    /**
     * Counts one request.
     *
     * @param key who asks, and for what
     * @param max how many requests a period may have
     * @param length how long a period lasts
     * @return how long to wait, if this request is one too many; empty if it may go on
     */
    Optional<Duration> count(String key, int max, Duration length) {
        Instant now = clock.instant();
        if (periods.size() >= MAX_KEYS) {
            // Forgetting everyone is better than running out of memory or refusing everyone.
            periods.clear();
        }
        Period period = periods.merge(key, new Period(now.plus(length), 1),
                (old, first) -> old.end().isAfter(now)
                        ? new Period(old.end(), Math.min(old.requests() + 1, max + 1)) : first);
        return period.requests() > max
                ? Optional.of(Duration.between(now, period.end())) : Optional.empty();
    }
}
