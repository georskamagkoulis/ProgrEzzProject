package gr.skam.tutor.dto;

import java.time.DayOfWeek;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * The most lessons a teacher would like to have on a day.
 *
 * @param day the day
 * @param atMost 0 to 20 lessons, a group being one; 0 for a day off
 */
public record DayWishInput(@NotNull DayOfWeek day,
        @NotNull @Min(0) @Max(20) Integer atMost) {
}
