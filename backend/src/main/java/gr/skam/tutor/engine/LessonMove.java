package gr.skam.tutor.engine;

import java.util.Objects;

/**
 * A lesson of the active timetable at another time this week.
 *
 * @param lesson the lesson, as it is in the active timetable
 * @param to its time this week; the same students, at the same home
 */
public record LessonMove(PlacedLesson lesson, WeekWindow to) {

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public LessonMove {
        Objects.requireNonNull(lesson, "lesson");
        Objects.requireNonNull(to, "to");
    }
}
