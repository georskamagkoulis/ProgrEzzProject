package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The name of a region a teacher works in.
 *
 * <p>No digits: a name with a number is most likely an address, which is never stored (GDPR).
 *
 * @param name the region's name, such as Σταυρός; with at least one letter, up to 80 characters
 */
public record RegionInput(
        @NotBlank @Size(max = 80) @Pattern(regexp = ONE_LETTER_AND_NO_DIGIT) String name) {

    // Or empty, which NotBlank reports. Written so that no text makes the check slow.
    private static final String ONE_LETTER_AND_NO_DIGIT = "([^\\p{N}\\p{L}]*\\p{L}\\P{N}*)?";

    /** Removes surrounding spaces and joins repeated ones, so they never make another name. */
    public RegionInput {
        name = Inputs.strip(name);
        if (name != null) {
            name = name.replaceAll("\\s+", " ");
        }
    }
}
