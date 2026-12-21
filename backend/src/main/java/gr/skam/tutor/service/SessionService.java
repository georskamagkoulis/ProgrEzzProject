package gr.skam.tutor.service;

import java.util.Optional;

import gr.skam.tutor.dto.SignedInTeacher;

/** The devices teachers are signed in on, each known by a secret token. */
public interface SessionService {

    /**
     * Opens a session for a teacher who proved who they are.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the token, which cannot be read again later
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    String open(Long teacherId);

    /**
     * Finds who a token belongs to. Keeps the session open for another 60 days,
     * counted from the first use of each day: use is recorded once in 24 hours.
     *
     * @param token the token as received; must not be {@code null}
     * @return the teacher; empty if the token is unknown, signed out, or was not used for 60
     *         days
     * @throws NullPointerException if {@code token} is {@code null}
     */
    Optional<SignedInTeacher> find(String token);

    /**
     * Signs one device out: its token stops working at once. Does nothing the second time.
     *
     * @param sessionId the session; must not be {@code null}
     */
    void close(Long sessionId);

    /**
     * Signs a teacher out of every device, such as after a lost phone: every token stops
     * working at once, this device's too.
     *
     * @param teacherId the teacher; must not be {@code null}
     */
    void closeAll(Long teacherId);
}
