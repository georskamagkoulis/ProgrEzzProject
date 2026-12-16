package gr.skam.tutor.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A new teacher account.
 *
 * @param displayName the name students see, up to 100 characters
 * @param email the login and contact address; stored trimmed and in lower case
 */
public record TeacherInput(
        @NotBlank @Size(max = 100) String displayName,
        @NotBlank @Email @Size(max = 254) String email) {

    /** Removes surrounding spaces, so a trailing space is neither invalid nor stored. */
    public TeacherInput {
        displayName = Inputs.strip(displayName);
        email = Inputs.strip(email);
    }
}
