package gr.skam.tutor.engine;

import java.util.Objects;

/**
 * A lesson of the active timetable that does not take place at its time this week.
 *
 * <p>The teacher decides. With a make-up, the whole lesson, every student of it, moves to
 * another time of the week that suits them all, the spare (make-up) hours included. Without,
 * it simply does not take place this week. A student who misses a group lesson that goes on
 * without them is not a cancellation: nothing in the week moves.
 *
 * @param lesson the lesson, as it is in the active timetable
 * @param makeUp whether it is to be made up this week
 */
public record Cancellation(PlacedLesson lesson, boolean makeUp) {

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if {@code lesson} is {@code null}
     */
    public Cancellation {
        Objects.requireNonNull(lesson, "lesson");
    }
}
