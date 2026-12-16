package gr.skam.tutor.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Average travel time between two regions, the same both ways.
 *
 * @param regionId one region
 * @param otherRegionId the other region, different from the first
 * @param minutes average minutes, 1 to 180
 */
public record TravelTimeInput(@NotNull Long regionId, @NotNull Long otherRegionId,
        @NotNull @Min(1) @Max(180) Integer minutes) {
}
