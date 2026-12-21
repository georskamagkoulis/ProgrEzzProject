package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotNull;

/**
 * A student's answer to the form, new or changed.
 *
 * @param student the student's data; checked by the service, so that its problems are listed
 *                together with a missing confirmation
 * @param confirmed whether the student confirmed being 15 or older, or that a parent knows;
 *                  anything but {@code true} is refused, unless the student confirmed before
 */
public record FormAnswer(@NotNull StudentInput student, Boolean confirmed) {
}
