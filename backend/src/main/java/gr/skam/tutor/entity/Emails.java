package gr.skam.tutor.entity;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Puts email addresses in one canonical form before they are stored or compared.
 *
 * <p>Without it, {@code Nikos@example.com} and {@code nikos@example.com } would be two
 * students, and a teacher who types a capital letter at login would not be found. Mail
 * providers treat addresses case-insensitively in practice, so lower case loses nothing.
 */
public final class Emails {

    private static final String GMAIL = "gmail.com";
    /** Two names of the same service. */
    private static final Set<String> GMAIL_DOMAINS = Set.of(GMAIL, "googlemail.com");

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

    /**
     * Tells whose mailbox an address most likely is, only for counting: many services deliver
     * {@code anna+1@} and {@code anna+2@} to {@code anna@}, and Gmail ignores dots as well. Never
     * send to it or store it as someone's address.
     *
     * @param email the address, as typed or stored
     * @return the same text for addresses that most likely reach the same person
     * @throws NullPointerException if {@code email} is {@code null}
     */
    public static String person(String email) {
        String address = normalize(email);
        int at = address.lastIndexOf('@');
        if (at < 0) {
            return address;
        }
        String name = address.substring(0, at);
        String domain = address.substring(at + 1);
        int plus = name.indexOf('+');
        // Not at the start: nothing would be left of the name.
        if (plus > 0) {
            name = name.substring(0, plus);
        }
        if (GMAIL_DOMAINS.contains(domain)) {
            return name.replace(".", "") + "@" + GMAIL;
        }
        return name + "@" + domain;
    }
}
