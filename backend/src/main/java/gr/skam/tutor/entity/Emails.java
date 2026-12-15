package gr.skam.tutor.entity;

import java.util.Locale;
import java.util.Objects;

/**
 * Puts email addresses in one canonical form before they are stored or compared.
 *
 * <p>Without it, {@code Nikos@example.com} and {@code nikos@example.com } would be two
 * students, and a teacher who types a capital letter at login would not be found. Mail
 * providers treat addresses case-insensitively in practice, so lower case loses nothing.
 */
public final class Emails {

    private Emails() {
        // Static helper only.
    }

    /**
     * Returns the canonical form of an address: surrounding spaces removed, lower case.
     *
     * <p>{@link Locale#ROOT} keeps the result the same on every machine; with a Turkish
     * default locale, for example, {@code "I".toLowerCase()} is a dotless i.
     *
     * @param email the address as typed
     * @return the address to store and to search by
     * @throws NullPointerException if {@code email} is {@code null}
     */
    public static String normalize(String email) {
        return Objects.requireNonNull(email, "email").strip().toLowerCase(Locale.ROOT);
    }
}
