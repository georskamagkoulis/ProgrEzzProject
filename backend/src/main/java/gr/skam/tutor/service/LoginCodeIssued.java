package gr.skam.tutor.service;

/**
 * A code was made and must reach the teacher, once it is safely stored.
 *
 * @param email where to send it
 * @param code the code itself, which is stored nowhere
 */
record LoginCodeIssued(String email, String code) {

    /** Leaves both out, so they can never reach a log. */
    @Override
    public String toString() {
        return "LoginCodeIssued[hidden]";
    }
}
