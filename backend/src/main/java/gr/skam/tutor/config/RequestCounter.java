package gr.skam.tutor.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Counts requests per key in periods that start with the first one. In memory only: addresses
 * of people are never stored, and a restart forgets them. With a second server, each would
 * count its own.
 *
 * <p>The memory has a limit. When it is full, only the periods that have ended are forgotten;
 * a key not yet counted then waits. Forgetting everyone instead would let whoever filled the
 * memory, on purpose and with many addresses, clear the limits of all others.
 */
final class RequestCounter {

    // Visible for testing.
    /** About 4 MB at most for each rule, however many addresses an attacker has. */
    static final int MAX_KEYS = 20_000;

    // Visible for testing.
    /** How long a key not yet counted waits while the memory is full of others. */
    static final Duration FULL_WAIT = Duration.ofMinutes(1);

    private final Map<String, Period> periods = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> nextSweep = new AtomicReference<>(Instant.MIN);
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
     * @param key who asks
     * @param max how many requests a period may have
     * @param length how long a period lasts
     * @return how long to wait, if this request is one too many or the memory has no room for
     *         a new key; empty if it may go on
     */
    Optional<Duration> count(String key, int max, Duration length) {
        Instant now = clock.instant();
        // Not atomic with the merge: requests at the same moment may pass the limit by a few,
        // at most one for each thread of the server.
        if (!periods.containsKey(key) && isFull(now)) {
            return Optional.of(FULL_WAIT);
        }
        Period period = periods.merge(key, new Period(now.plus(length), 1),
                (old, first) -> old.end().isAfter(now)
                        ? new Period(old.end(), Math.min(old.requests() + 1, max + 1)) : first);
        return period.requests() > max
                ? Optional.of(Duration.between(now, period.end())) : Optional.empty();
    }

    /** Whether there is no room for a new key, even after forgetting the periods that ended. */
    private boolean isFull(Instant now) {
        if (periods.size() < MAX_KEYS) {
            return false;
        }
        Instant due = nextSweep.get();
        // A sweep reads every period: once a minute at most, so a full memory costs little.
        if (!now.isBefore(due) && nextSweep.compareAndSet(due, now.plus(FULL_WAIT))) {
            periods.values().removeIf(period -> !period.end().isAfter(now));
        }
        return periods.size() >= MAX_KEYS;
    }
}
