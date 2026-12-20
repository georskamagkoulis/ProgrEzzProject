package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

import gr.skam.tutor.entity.WeeklyInterval;
import jakarta.validation.constraints.NotNull;

/**
 * A weekly time window as submitted, before it is checked.
 *
 * <p>The order of start and end and the 15-minute step are checked by the service, which
 * reports them together with every other problem.
 *
 * @param day the weekday
 * @param start the first minute
 * @param end the end, exclusive
 */
public record WindowInput(@NotNull DayOfWeek day, @NotNull LocalTime start,
        @NotNull LocalTime end) {

    /**
     * Returns a stored window in the form it is submitted in.
     *
     * @param interval the stored window; must not be {@code null}
     * @return the same day and times
     */
    public static WindowInput of(WeeklyInterval interval) {
        return new WindowInput(interval.day(), interval.start(), interval.end());
    }
}
