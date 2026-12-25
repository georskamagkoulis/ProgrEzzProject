package gr.skam.tutor.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Counts something per key, in days that start with the first one of each key. Days that ended
 * are forgotten when the next one of any key is counted. Not safe
 * across threads: see {@link EmailLimits}.
 *
 * @param <K> what it counts for, such as the id of a student
 */
final class DayCounts<K> {

    private static final Duration DAY = Duration.ofHours(24);

    private final Map<K, Day> daysByKey = new HashMap<>();
    private final int max;

    /**
     * Creates an empty count.
     *
     * @param max how many a key may have in a day; positive
     */
    DayCounts(int max) {
        this.max = max;
    }

    /** How many a key has had since the first of the day. */
    private record Day(Instant end, int count) {
    }

    /** Tells how long a key that had all of its day must wait; empty if it may have one more. */
    Optional<Duration> waitFor(K key, Instant now) {
        return Optional.ofNullable(daysByKey.get(key))
                .filter(day -> day.end().isAfter(now) && day.count() >= max)
                .map(day -> Duration.between(now, day.end()));
    }

    /** Counts one more for a key. */
    void add(K key, Instant now) {
        daysByKey.values().removeIf(day -> !day.end().isAfter(now));
        daysByKey.merge(key, new Day(now.plus(DAY), 1),
                (day, first) -> new Day(day.end(), day.count() + 1));
    }
}
