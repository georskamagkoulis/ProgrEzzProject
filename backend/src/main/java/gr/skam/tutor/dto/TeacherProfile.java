package gr.skam.tutor.dto;

/**
 * A teacher's own account, as the app shows it.
 *
 * @param displayName the name students see
 * @param email the address they sign in with
 */
public record TeacherProfile(String displayName, String email) {

    /** Leaves the address out, so it can never reach a log. */
    @Override
    public String toString() {
        return "TeacherProfile[hidden]";
    }
}
