package gr.skam.tutor.entity;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embeddable;

/**
 * A stretch of time that repeats every week, such as Tuesday 17:00-20:00.
 *
 * <p>Half-open, {@code [start, end)}: Tuesday 17:00-18:00 and Tuesday 18:00-19:00 touch but
 * do not overlap. Never crosses midnight. Both ends fall on a quarter hour
 * ({@value #STEP_MINUTES}-minute step), the same rule the database enforces and the engine
 * relies on when it divides the week into slots. Shared by the teacher's time windows and
 * the students' preferences, so these rules are written once.
 *
 * @param day the weekday the interval repeats on
 * @param start the first minute of the interval, on a quarter hour
 * @param end the end of the interval, exclusive; after {@code start}, on a quarter hour
 */
@Embeddable
public record WeeklyInterval(
        @Convert(converter = DayOfWeekConverter.class)
        @Column(name = "day_of_week", nullable = false)
        DayOfWeek day,
        @Column(name = "start_time", nullable = false)
        LocalTime start,
        @Column(name = "end_time", nullable = false)
        LocalTime end) {

    /** Every start and end time is a multiple of this many minutes past the hour. */
    public static final int STEP_MINUTES = 15;

    private static final int LESSON_START_STEP_MINUTES = 30;

    /**
     * Checks the interval as it is created, from code or from the database.
     *
     * @throws NullPointerException if any component is {@code null}
     * @throws IllegalArgumentException if {@code end} is not after {@code start}, or either is
     *                                  not on a quarter hour (including seconds)
     */
    public WeeklyInterval {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("end must be after start: " + start + "-" + end);
        }
        requireStep(start);
        requireStep(end);
    }

    private static void requireStep(LocalTime time) {
        if (!isOnStep(time)) {
            throw new IllegalArgumentException(
                    "time must be on a " + STEP_MINUTES + "-minute step: " + time);
        }
    }

    /**
     * Tells whether a time can start or end an interval: on a quarter hour, no seconds.
     *
     * <p>Lets a service report a wrong time as a problem before it tries to build the
     * interval, which would throw.
     *
     * @param time the time to check
     * @return {@code true} for times such as 17:00 or 17:45, {@code false} for 17:10 or 17:00:30
     */
    public static boolean isOnStep(LocalTime time) {
        return time.getMinute() % STEP_MINUTES == 0 && time.getSecond() == 0
                && time.getNano() == 0;
    }

    /**
     * Tells whether this interval and another share at least one minute.
     *
     * @param other the interval to compare with
     * @return {@code true} if both are on the same day and overlap; intervals that only touch
     *         (one ends when the other starts) do not overlap
     */
    public boolean overlaps(WeeklyInterval other) {
        return day == other.day && start.isBefore(other.end) && other.start.isBefore(end);
    }

    /**
     * Tells whether another interval lies completely inside this one.
     *
     * @param other the interval that should fit
     * @return {@code true} if {@code other} is on the same day and within {@code [start, end)};
     *         an interval contains itself
     */
    public boolean contains(WeeklyInterval other) {
        return day == other.day && !other.start.isBefore(start) && !other.end.isAfter(end);
    }

    /**
     * Returns the longest lesson that fits. Lessons start only on :00 and :30, so the time
     * before the first of these does not count: 17:15 to 18:15 fits 45 minutes, not 60.
     *
     * @return the length in minutes; 0 if no lesson can start inside
     */
    public long longestLessonMinutes() {
        int sinceHalfHour = start.getMinute() % LESSON_START_STEP_MINUTES;
        int wait = sinceHalfHour == 0 ? 0 : LESSON_START_STEP_MINUTES - sinceHalfHour;
        return Math.max(0, Duration.between(start, end).toMinutes() - wait);
    }
}
