package gr.skam.tutor.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Counts something per key, in periods that start with the first one of each key. Periods that
 * ended are forgotten when the next one of any key is counted. Not safe across threads: whoever
 * owns one guards it.
 *
 * @param <K> what it counts for, such as the id of a student
 */
final class PeriodCounts<K> {

    private final Map<K, Period> periodsByKey = new HashMap<>();
    private final int max;
    private final Duration length;

    /**
     * Creates an empty count.
     *
     * @param max how many a key may have in a period; positive
     * @param length how long a period lasts; positive
     */
    PeriodCounts(int max, Duration length) {
        this.max = max;
        this.length = length;
    }

    /** How many a key has had since the first of the period. */
    private record Period(Instant end, int count) {
    }

    /** Tells how long a key that had all of its period must wait; empty if it may have more. */
    Optional<Duration> waitFor(K key, Instant now) {
        return Optional.ofNullable(periodsByKey.get(key))
                .filter(period -> period.end().isAfter(now) && period.count() >= max)
                .map(period -> Duration.between(now, period.end()));
    }

    /** Counts one more for a key. */
    void add(K key, Instant now) {
        periodsByKey.values().removeIf(period -> !period.end().isAfter(now));
        periodsByKey.merge(key, new Period(now.plus(length), 1),
                (period, first) -> new Period(period.end(), period.count() + 1));
    }
}
