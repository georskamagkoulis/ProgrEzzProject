package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A new subject.
 *
 * @param name the subject's name, such as Αρχαία; unique per teacher, up to 80 characters
 */
public record SubjectInput(@NotBlank @Size(max = 80) String name) {

    /** Removes surrounding spaces, so " Αρχαία " and "Αρχαία" are the same subject. */
    public SubjectInput {
        name = Inputs.strip(name);
    }
}
