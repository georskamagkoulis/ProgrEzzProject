package gr.skam.tutor.dto;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;

/** Helpers shared by the input records. */
final class Inputs {

    // Controls (C0 and C1), invisible format characters (such as zero width and right-to-left
    // marks), lone surrogates, and line and paragraph separators, in all of Unicode.
    private static final Pattern UNSEEN = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Cs}\\p{Zl}\\p{Zp}]");

    private Inputs() {
        // Static helper only.
    }

    /**
     * Treats a missing list as empty; {@code @NotEmpty} still reports it where a list is
     * required.
     *
     * <p>Records then copy the result with
     * {@code Collections.unmodifiableList(new ArrayList<>(...))}, not {@link List#copyOf}:
     * {@code null} elements must reach Bean Validation and be reported as REQUIRED, not fail
     * while the record is built.
     */
    static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    /**
     * Removes surrounding spaces, which phone keyboards often add after a word, and characters
     * nobody types or sees: PostgreSQL refuses a text with the character 0, a line break has no
     * place in a name or an email's header, and a right-to-left mark or a zero width space
     * could make one student's name look like another's on the teacher's list. Then composes
     * accented letters (NFC), so that the same name typed on two phones is the same text.
     *
     * <p>Keeps {@code null} for Bean Validation to report as REQUIRED.
     */
    static String strip(String text) {
        return text == null ? null
                : Normalizer.normalize(UNSEEN.matcher(text).replaceAll(""), Normalizer.Form.NFC)
                        .strip();
    }
}
