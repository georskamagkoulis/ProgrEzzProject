package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A teacher's whole week, replacing the previous one.
 *
 * <p>A missing list counts as empty.
 *
 * @param work hours the teacher wants to teach; may be empty while setting up
 * @param blocked hours taken by the tutoring school, subtracted from {@code work}
 * @param makeup spare hours for rescheduling cancelled lessons; must not overlap {@code work}
 */
public record WeekInput(
        @Size(max = 50) List<@NotNull @Valid WindowInput> work,
        @Size(max = 50) List<@NotNull @Valid WindowInput> blocked,
        @Size(max = 50) List<@NotNull @Valid WindowInput> makeup) {

    /** Copies the lists; a missing list becomes empty, {@code null} elements are kept. */
    public WeekInput {
        work = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(work)));
        blocked = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(blocked)));
        makeup = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(makeup)));
    }
}
