package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A teacher signing in with their Google account.
 *
 * @param idToken the proof that Google gave the app, as it is
 */
public record GoogleLoginRequest(@NotBlank @Size(max = 8192) String idToken) {

    /** Leaves the proof out, so it can never reach a log. */
    @Override
    public String toString() {
        return "GoogleLoginRequest[hidden]";
    }
}
