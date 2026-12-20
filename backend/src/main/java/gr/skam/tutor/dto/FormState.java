package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotNull;

/**
 * A teacher opening or closing their student form.
 *
 * @param open whether students can fill it in from now on
 */
public record FormState(@NotNull Boolean open) {
}
