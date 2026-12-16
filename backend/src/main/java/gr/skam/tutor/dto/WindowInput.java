package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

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
}
