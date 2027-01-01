package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * All that a teacher would like of every timetable, replacing what they wished before.
 *
 * <p>Read back in the same form, so the app changes what it got and sends it all again. Up to
 * ten wishes together, which the service checks.
 *
 * @param regions the days for a region, each region at most once; in JSON it must be there,
 *        even if empty
 * @param days the most lessons on a day, each day at most once; in JSON likewise
 */
public record WishesInput(
        @JsonProperty(required = true) List<@NotNull @Valid RegionWishInput> regions,
        @JsonProperty(required = true) List<@NotNull @Valid DayWishInput> days) {

    /** Copies the lists; a missing list becomes empty, {@code null} elements are kept. */
    public WishesInput {
        regions = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(regions)));
        days = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(days)));
    }
}
