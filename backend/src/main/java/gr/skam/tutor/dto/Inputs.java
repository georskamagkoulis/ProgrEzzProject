package gr.skam.tutor.dto;

import java.util.List;

/** Helpers shared by the input records. */
final class Inputs {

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
     * Removes surrounding spaces, which phone keyboards often add after a word.
     *
     * <p>Keeps {@code null} for Bean Validation to report as REQUIRED.
     */
    static String strip(String text) {
        return text == null ? null : text.strip();
    }
}
