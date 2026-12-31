package gr.skam.tutor.service;

import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;

/**
 * Sorts names the way Greek readers expect, whatever the database collation.
 *
 * <p>Accents count only to break ties: Αθηνά comes before Άννα, as in a Greek dictionary.
 * Sorting by Unicode code point would put Άννα (Ά is U+0386) before every name starting with
 * an unaccented Α.
 */
final class GreekOrder {

    private static final Locale GREEK = Locale.forLanguageTag("el");

    private GreekOrder() {
        // Static helper only.
    }

    /** Returns a new comparator; a Collator is not safe to share between threads. */
    static Comparator<String> names() {
        Collator collator = Collator.getInstance(GREEK);
        return collator::compare;
    }

    /**
     * Returns a new comparator that finds two names equal when only accents, capitals, spaces
     * or dashes differ: Νέα Ιωνία and ΝΕΑ ΙΩΝΙΑ.
     */
    static Comparator<String> sameLetters() {
        Collator collator = Collator.getInstance(GREEK);
        collator.setStrength(Collator.PRIMARY);
        return collator::compare;
    }
}
