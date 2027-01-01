package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A teacher signing in with the code they received.
 *
 * @param requestId the secret this device was given when it asked for the code
 * @param code the eight digits
 */
public record LoginRequest(
        @NotBlank @Size(max = 100) String requestId,
        @NotNull @Pattern(regexp = "[0-9]{8}") String code) {

    /** Removes surrounding spaces, which come along when the code is pasted. */
    public LoginRequest {
        code = Inputs.strip(code);
    }

    /** Leaves both out, so they can never reach a log. */
    @Override
    public String toString() {
        return "LoginRequest[hidden]";
    }
}
