package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import gr.skam.tutor.entity.WishedDays;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * On which days a teacher would like to have lessons in a region.
 *
 * @param regionId one of the teacher's regions
 * @param rule whether {@code days} are the only ones, or the ones to avoid
 * @param days one to six days; a day given twice counts once
 */
public record RegionWishInput(@NotNull Long regionId, @NotNull WishedDays rule,
        @NotEmpty @Size(max = 7) List<@NotNull DayOfWeek> days) {

    /** Copies the list; a missing list becomes empty, {@code null} elements are kept. */
    public RegionWishInput {
        days = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(days)));
    }
}
