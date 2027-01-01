package gr.skam.tutor.service;

import java.util.Optional;

/**
 * Signing in without a password: a one-time code goes to the teacher's email. Accounts are not
 * made here; an address without one is never told so.
 */
public interface LoginService {

    /**
     * Sends a new code to a teacher, at most thirty in 24 hours. The code works only with the
     * secret returned here, so whoever knows just the email can neither use up its tries nor
     * replace it. Codes asked for earlier still work, each with its own secret.
     *
     * <p>Says nothing when no code was sent, because the address has no account or had too
     * many codes: the answer must not reveal who uses the app. The slow parts, hashing and
     * mailing, take the same time for both; a few quick queries still differ.
     *
     * @param email the address as typed; must not be {@code null}
     * @return the secret of this request, also when no code was sent
     * @throws NullPointerException if {@code email} is {@code null}
     */
    String sendCode(String email);

    /**
     * Signs a teacher in. A code works once, for ten minutes and at most five tries.
     *
     * @param requestId what {@link #sendCode} returned to this device; must not be {@code null}
     * @param code the code as typed; must not be {@code null}
     * @return the token of the new session; empty if the code is wrong, used, expired, tried
     *         too often or of another request, or the address has no account, all alike
     * @throws NullPointerException if an argument is {@code null}
     */
    Optional<String> login(String requestId, String code);
}
