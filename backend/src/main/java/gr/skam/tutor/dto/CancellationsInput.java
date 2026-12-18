package gr.skam.tutor.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * The cancellations of one week, as submitted.
 *
 * @param weekStart the Monday of the week; the service checks that it is one
 * @param cancellations one or two cancelled lessons; a missing list counts as empty
 */
public record CancellationsInput(
        @NotNull LocalDate weekStart,
        @NotEmpty @Size(max = 2) List<@NotNull @Valid CancellationInput> cancellations) {

    /** Copies the list; a missing list becomes empty, {@code null} elements are kept. */
    public CancellationsInput {
        cancellations = Collections.unmodifiableList(
                new ArrayList<>(Inputs.orEmpty(cancellations)));
    }
}
