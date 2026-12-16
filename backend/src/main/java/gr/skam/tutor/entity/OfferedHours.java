package gr.skam.tutor.entity;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Works out the hours a teacher offers to students: working hours minus blocked hours.
 *
 * <p>These are the hours the student form shows as choices, and the only hours the engine may
 * use. Plain Java with no Spring or database, so the engine can call it too; it lives next to
 * {@link WeeklyInterval} as a rule of the domain, not of a service.
 *
 * <p>Works on a grid of 15-minute slots: each day is 96 slots, working windows switch slots
 * on, blocked windows switch them off, and every run of switched-on slots becomes one offered
 * interval. Adjacent or overlapping working windows therefore merge into one.
 */
public final class OfferedHours {

    private static final int STEP_SECONDS = WeeklyInterval.STEP_MINUTES * 60;
    private static final int SLOTS_PER_DAY = 24 * 60 / WeeklyInterval.STEP_MINUTES;

    private OfferedHours() {
        // Static helper only.
    }

    /**
     * Subtracts blocked windows from working windows.
     *
     * @param work the teacher's working windows, in any order, possibly overlapping
     * @param blocked the windows taken by the tutoring school, in any order
     * @return the offered intervals, Monday first and by start time, none overlapping or
     *         touching another on the same day; empty if nothing is left
     */
    public static List<WeeklyInterval> compute(List<WeeklyInterval> work,
            List<WeeklyInterval> blocked) {
        List<WeeklyInterval> offered = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            boolean[] open = new boolean[SLOTS_PER_DAY];
            mark(open, work, day, true);
            mark(open, blocked, day, false);
            collectRuns(open, day, offered);
        }
        return List.copyOf(offered);
    }

    /**
     * Tells whether a wanted window lies completely inside the offered hours.
     *
     * @param offered the result of {@link #compute}
     * @param wanted the window to check, such as a student's preference
     * @return {@code true} if one offered interval contains it; because offered intervals
     *         never touch, this is the same as lying inside their union
     */
    public static boolean covers(List<WeeklyInterval> offered, WeeklyInterval wanted) {
        return offered.stream().anyMatch(interval -> interval.contains(wanted));
    }

    private static void mark(boolean[] slots, List<WeeklyInterval> intervals, DayOfWeek day,
            boolean value) {
        for (WeeklyInterval interval : intervals) {
            if (interval.day() == day) {
                Arrays.fill(slots, slot(interval.start()), slot(interval.end()), value);
            }
        }
    }

    // A run can never reach the end of the day: an interval ends at 23:45 at the latest,
    // because 24:00 is not a LocalTime, so time(SLOTS_PER_DAY) is never called.
    private static void collectRuns(boolean[] open, DayOfWeek day, List<WeeklyInterval> out) {
        int runStart = -1;
        for (int slot = 0; slot <= open.length; slot++) {
            boolean isOpen = slot < open.length && open[slot];
            if (isOpen && runStart < 0) {
                runStart = slot;
            } else if (!isOpen && runStart >= 0) {
                out.add(new WeeklyInterval(day, time(runStart), time(slot)));
                runStart = -1;
            }
        }
    }

    private static int slot(LocalTime time) {
        return time.toSecondOfDay() / STEP_SECONDS;
    }

    private static LocalTime time(int slot) {
        return LocalTime.ofSecondOfDay((long) slot * STEP_SECONDS);
    }
}
