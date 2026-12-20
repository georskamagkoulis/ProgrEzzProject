package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.Objects;
import java.util.Set;

/**
 * A lesson of the active timetable that does not take place at its time this week.
 *
 * <p>The teacher decides. With a make-up, the whole lesson, every student of it, moves to
 * another time of the week that suits them all, the spare (make-up) hours included. Without,
 * it simply does not take place this week. A student who misses a group lesson that goes on
 * without them is not a cancellation: nothing in the week moves.
 *
 * @param lesson the lesson, at its time this week until now
 * @param makeUp whether it is to be made up this week
 * @param missedDays days of the week the make-up must avoid besides the lesson's own, as when
 *                   a lesson already made up once is cancelled again
 */
public record Cancellation(PlacedLesson lesson, boolean makeUp, Set<DayOfWeek> missedDays) {

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if {@code lesson} or {@code missedDays} is {@code null}
     */
    public Cancellation {
        Objects.requireNonNull(lesson, "lesson");
        missedDays = Set.copyOf(missedDays);
    }

    /**
     * A lesson cancelled for the first time this week.
     *
     * @param lesson the lesson, at its time this week until now
     * @param makeUp whether it is to be made up this week
     */
    public Cancellation(PlacedLesson lesson, boolean makeUp) {
        this(lesson, makeUp, Set.of());
    }
}
