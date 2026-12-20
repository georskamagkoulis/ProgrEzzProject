package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * All of a teacher's lesson length rules, replacing the previous ones.
 *
 * <p>Read back in the same form, so the app changes what it got and sends it all again.
 *
 * @param durations one rule per group size, covering 1, 2, 3... without gaps
 */
public record DurationsInput(
        @NotEmpty @Size(max = 6) List<@NotNull @Valid DurationInput> durations) {

    /** Copies the list; a missing list becomes empty, {@code null} elements are kept. */
    public DurationsInput {
        durations = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(durations)));
    }
}
