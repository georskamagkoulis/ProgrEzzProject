package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Objects;

/**
 * A moment inside the week being changed: "now", when the week has already begun.
 *
 * @param day the day
 * @param time the time of day, to any precision
 */
public record WeekMoment(DayOfWeek day, LocalTime time) {

    private static final int SECONDS_PER_MINUTE = 60;

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public WeekMoment {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(time, "time");
    }

    /**
     * The first slot that starts after this moment: everything that starts at or before it
     * has begun, or is about to, and stays as it is.
     */
    int firstFreeSlot() {
        int slotOfDay = time.toSecondOfDay() / (WeekWindow.SLOT_MINUTES * SECONDS_PER_MINUTE);
        return (day.getValue() - 1) * WeekWindow.SLOTS_PER_DAY + slotOfDay + 1;
    }
}
