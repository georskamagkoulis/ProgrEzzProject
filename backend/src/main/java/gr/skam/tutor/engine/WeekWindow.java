package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Objects;

/**
 * A stretch of time in the weekly timetable: a day and a start and end time of day.
 *
 * <p>Half-open, {@code [start, end)}: 17:00-18:00 and 18:00-19:00 touch but do not overlap.
 * Never crosses midnight, so the latest end is 23:45. Both times are on a quarter hour.
 *
 * <p>Inside the engine, time is counted in slots of {@value #SLOT_MINUTES} minutes from Monday
 * 00:00: slot 0 is Monday 00:00-00:15, slot 96 is Tuesday 00:00-00:15. A window covers the
 * slots {@code [startSlot(), endSlot())}. Whole numbers make "does this lesson fit?" a
 * comparison of integers, which is what the solver works with.
 *
 * @param day the day of the week
 * @param start the start time, on a quarter hour
 * @param end the end time, on a quarter hour and after {@code start}
 */
public record WeekWindow(DayOfWeek day, LocalTime start, LocalTime end) {

    /** The length of one slot, the smallest step of every time in the timetable. */
    static final int SLOT_MINUTES = 15;

    /** The number of slots in one day. */
    static final int SLOTS_PER_DAY = (int) (Duration.ofDays(1).toMinutes() / SLOT_MINUTES);

    /**
     * The step between two lesson starts: two slots, so lessons start on :00 and :30 only.
     * Slot 0 is Monday 00:00, so a start is on the hour or half hour exactly when its slot is a
     * multiple of this.
     */
    static final int SLOTS_PER_START = 2;

    /** Slot 0 is Monday 00:00, so a slot is on the hour when it is a multiple of this. */
    static final int SLOTS_PER_HOUR = (int) (Duration.ofHours(1).toMinutes() / SLOT_MINUTES);

    private static final int SECONDS_PER_SLOT = (int) Duration.ofMinutes(SLOT_MINUTES)
            .toSeconds();

    /**
     * Checks the window as it is created.
     *
     * @throws NullPointerException if any component is {@code null}
     * @throws IllegalArgumentException if {@code end} is not after {@code start}, or either is
     *         not on a quarter hour
     */
    public WeekWindow {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("end must be after start: " + start + "-" + end);
        }
        if (!onSlotBoundary(start) || !onSlotBoundary(end)) {
            throw new IllegalArgumentException("not on a quarter hour: " + start + "-" + end);
        }
    }

    /** Returns the first slot of the window, counted from Monday 00:00. */
    int startSlot() {
        return slotOf(day, start);
    }

    /** Returns the slot just after the window; the window covers up to, not including, it. */
    int endSlot() {
        return slotOf(day, end);
    }

    /** Returns the day a slot belongs to. */
    static DayOfWeek dayOf(int slot) {
        return DayOfWeek.of(slot / SLOTS_PER_DAY + 1);
    }

    /** Returns the time of day at which a slot starts. */
    static LocalTime timeOf(int slot) {
        return LocalTime.ofSecondOfDay((long) (slot % SLOTS_PER_DAY) * SECONDS_PER_SLOT);
    }

    private static int slotOf(DayOfWeek day, LocalTime time) {
        return (day.getValue() - 1) * SLOTS_PER_DAY + time.toSecondOfDay() / SECONDS_PER_SLOT;
    }

    private static boolean onSlotBoundary(LocalTime time) {
        return time.toSecondOfDay() % SECONDS_PER_SLOT == 0 && time.getNano() == 0;
    }
}
