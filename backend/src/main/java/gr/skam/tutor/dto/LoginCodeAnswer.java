package gr.skam.tutor.dto;

/**
 * The answer to a teacher asking for a code, the same whether or not one was sent.
 *
 * @param requestId the secret to send back with the code, which works only together with it;
 *                  shown only here, never again
 */
public record LoginCodeAnswer(String requestId) {

    /** Leaves the secret out, so it can never reach a log. */
    @Override
    public String toString() {
        return "LoginCodeAnswer[hidden]";
    }
}
