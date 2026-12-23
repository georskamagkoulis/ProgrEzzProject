package gr.skam.tutor.service;

/**
 * An email ready to send.
 *
 * @param to the address
 * @param subject the subject line
 * @param text the plain text
 */
record Letter(String to, String subject, String text) {

    /** Leaves everything out, so that no address, name or link can reach a log. */
    @Override
    public String toString() {
        return "Letter[hidden]";
    }
}
