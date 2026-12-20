package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * All of a teacher's travel times, replacing the previous ones.
 *
 * <p>Read back in the same form, so the app changes what it got and sends it all again.
 *
 * @param travelTimes one entry per region pair; each pair at most once, in either order;
 *        in JSON it must be there, even if empty
 */
public record TravelTimesInput(
        @JsonProperty(required = true)
        @Size(max = 300) List<@NotNull @Valid TravelTimeInput> travelTimes) {

    /** Copies the list; a missing list becomes empty, {@code null} elements are kept. */
    public TravelTimesInput {
        travelTimes = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(travelTimes)));
    }
}
