package gr.skam.tutor.dto;

import java.util.List;
import java.util.Objects;

/**
 * What the "make timetable" button gives: the best timetable and up to two alternatives, all
 * saved as drafts.
 *
 * @param best the best timetable found
 * @param alternatives up to two alternatives, each different enough from the best and from
 *                     each other, cheapest first (see {@link Trade}); fewer, or none, when no
 *                     such timetable places as many lessons as the best
 */
public record TimetableChoices(Timetable best, List<Alternative> alternatives) {

    /**
     * Keeps an unmodifiable copy of the alternatives.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public TimetableChoices {
        Objects.requireNonNull(best, "best");
        alternatives = List.copyOf(alternatives);
    }
}
