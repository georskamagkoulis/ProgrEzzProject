package gr.skam.tutor.dto;

import java.util.Objects;

/**
 * An alternative timetable and what it pays compared with the best one.
 *
 * @param timetable the alternative, saved as a draft the teacher can make active
 * @param pays how much worse than the best it is, weight by weight
 */
public record Alternative(Timetable timetable, Trade pays) {

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public Alternative {
        Objects.requireNonNull(timetable, "timetable");
        Objects.requireNonNull(pays, "pays");
    }
}
