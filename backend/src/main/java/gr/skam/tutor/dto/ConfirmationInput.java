package gr.skam.tutor.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * The teacher's "yes" to a proposed week: the cancellations it was made for, and the week they
 * saw. The service checks the cancellations, as it does for the proposal.
 *
 * @param weekStart the Monday of the week
 * @param cancellations the cancelled lessons, as sent for the proposal
 * @param seen the week before and after, as the proposal showed it
 */
public record ConfirmationInput(LocalDate weekStart, List<CancellationInput> cancellations,
        @NotNull SeenWeek seen) {

    /** Copies the list; a missing list becomes empty, {@code null} elements are kept. */
    public ConfirmationInput {
        cancellations = Collections.unmodifiableList(
                new ArrayList<>(Inputs.orEmpty(cancellations)));
    }

    /**
     * Returns the cancellations as they were sent for the proposal.
     *
     * @return the week and its cancelled lessons, not checked yet
     */
    public CancellationsInput request() {
        return new CancellationsInput(weekStart, cancellations);
    }
}
