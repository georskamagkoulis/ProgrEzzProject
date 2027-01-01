package gr.skam.tutor.service;

import java.util.Objects;
import java.util.Optional;

/**
 * Who Google says is signing in.
 *
 * @param sub the account's own number, the same for ever and never of another account
 * @param ownEmail the account's email, only if Google itself answers for who owns it; empty for
 *                 an address of another provider, which may belong to somebody else by now
 */
record GoogleAccount(String sub, Optional<String> ownEmail) {

    GoogleAccount {
        Objects.requireNonNull(sub, "sub");
        Objects.requireNonNull(ownEmail, "ownEmail");
    }

    /** Leaves both out, so they can never reach a log. */
    @Override
    public String toString() {
        return "GoogleAccount[hidden]";
    }
}
