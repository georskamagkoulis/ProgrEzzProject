package gr.skam.tutor.service;

import java.time.Duration;
import java.time.Instant;

/**
 * Hands out moments, at most so many for each day. Once a day is full, the next ones are for
 * the day after it, and so on: nothing is refused, it only waits. Not safe across threads: see
 * {@link EmailLimits}.
 */
final class DailySlots {

    private static final Duration DAY = Duration.ofHours(24);

    private final int max;
    private Instant dayStart = Instant.EPOCH;
    // Those of the current day and of all the days after it.
    private int taken;

    /**
     * Creates the slots, all of them free.
     *
     * @param max how many a day has; positive
     */
    DailySlots(int max) {
        this.max = max;
    }

    /**
     * Takes the next free slot.
     *
     * @param now the current time, never earlier than in the call before
     * @return {@code now}, or the start of the first day with a free slot
     */
    Instant take(Instant now) {
        startDay(now);
        int daysLater = taken / max;
        taken++;
        return daysLater == 0 ? now : dayStart.plus(DAY.multipliedBy(daysLater));
    }

    /** Tells whether the next slot would be for now. */
    boolean hasRoom(Instant now) {
        startDay(now);
        return taken < max;
    }

    /** Leaves behind the days that ended, each with the slots it had. */
    private void startDay(Instant now) {
        while (taken > 0 && !now.isBefore(dayStart.plus(DAY))) {
            dayStart = dayStart.plus(DAY);
            taken = Math.max(0, taken - max);
        }
        if (taken == 0) {
            dayStart = now;
        }
    }
}
