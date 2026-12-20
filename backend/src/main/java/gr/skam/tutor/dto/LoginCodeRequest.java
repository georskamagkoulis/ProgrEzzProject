package gr.skam.tutor.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A teacher asking for a code to sign in.
 *
 * @param email the address of their account
 */
public record LoginCodeRequest(@NotBlank @Email @Size(max = 254) String email) {

    /** Removes surrounding spaces: phone keyboards add one after a suggestion. */
    public LoginCodeRequest {
        email = Inputs.strip(email);
    }

    /** Leaves the address out, so it can never reach a log. */
    @Override
    public String toString() {
        return "LoginCodeRequest[hidden]";
    }
}
