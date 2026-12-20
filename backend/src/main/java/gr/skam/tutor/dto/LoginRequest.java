package gr.skam.tutor.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A teacher signing in with the code they received.
 *
 * @param email the address the code was sent to
 * @param code the eight digits
 */
public record LoginRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Pattern(regexp = "[0-9]{8}") String code) {

    /** Removes surrounding spaces, which come along when the code is pasted. */
    public LoginRequest {
        email = Inputs.strip(email);
        code = Inputs.strip(code);
    }

    /** Leaves the code out, so it can never reach a log. */
    @Override
    public String toString() {
        return "LoginRequest[email and code hidden]";
    }
}
