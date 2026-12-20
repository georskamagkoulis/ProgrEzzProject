package gr.skam.tutor.dto;

/**
 * The personal link of one student, to change their answer.
 *
 * @param token the secret part of the link; shown only here, never again
 */
public record AnswerLink(String token) {

    /** Leaves the token out, so it can never reach a log. */
    @Override
    public String toString() {
        return "AnswerLink[token hidden]";
    }
}
