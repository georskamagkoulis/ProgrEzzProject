package gr.skam.tutor.dto;

/**
 * A successful sign-in.
 *
 * @param token the secret the app sends with every request as {@code Authorization: Bearer};
 *              shown only here, never again
 */
public record LoginAnswer(String token) {

    /** Leaves the token out, so it can never reach a log. */
    @Override
    public String toString() {
        return "LoginAnswer[token hidden]";
    }
}
