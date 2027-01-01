package gr.skam.tutor.service;

import java.util.Optional;

/**
 * Signing in with a Google account, next to the codes of {@link LoginService}. Accounts are not
 * made here either.
 */
public interface GoogleLoginService {

    /**
     * Signs a teacher in with the proof that Google gave the app.
     *
     * @param idToken the proof; must not be {@code null}
     * @return the token of the new session; empty if the proof is not valid or could not be
     *         checked, or no teacher signs in with that account, all alike: a code still works
     * @throws NullPointerException if {@code idToken} is {@code null}
     */
    Optional<String> login(String idToken);
}
