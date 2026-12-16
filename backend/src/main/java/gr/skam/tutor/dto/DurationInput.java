package gr.skam.tutor.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * One lesson length rule.
 *
 * <p>Numbers are {@code Integer} so a missing value is reported as REQUIRED, not read as 0.
 *
 * @param groupSize number of students in the lesson, 1 to 6
 * @param minutes length of the lesson, 15 to 240, in 15-minute steps
 */
public record DurationInput(@NotNull @Min(1) @Max(6) Integer groupSize,
        @NotNull @Min(15) @Max(240) Integer minutes) {
}
