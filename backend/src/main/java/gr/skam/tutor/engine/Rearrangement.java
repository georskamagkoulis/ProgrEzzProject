package gr.skam.tutor.engine;

import java.util.List;
import java.util.Objects;

/**
 * One week of the active timetable, rearranged after cancellations: who changes and when.
 *
 * @param lessons the lessons of the week, at their times this week, in week order; without
 *                the cancelled lessons not made up
 * @param makeUps the cancelled lessons made up, with their new times, in week order
 * @param moves the other lessons that move, with their new times, in week order
 * @param noMakeUp the cancelled lessons to be made up that found no time
 * @param score the cost under each weight
 * @param provenBest {@code true} if the solver proved, weight by weight, that no better
 *                   week exists
 */
public record Rearrangement(List<PlacedLesson> lessons, List<LessonMove> makeUps,
        List<LessonMove> moves, List<PlacedLesson> noMakeUp, WeekScore score,
        boolean provenBest) {

    /**
     * Keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a list, an element or {@code score} is {@code null}
     */
    public Rearrangement {
        lessons = List.copyOf(lessons);
        makeUps = List.copyOf(makeUps);
        moves = List.copyOf(moves);
        noMakeUp = List.copyOf(noMakeUp);
        Objects.requireNonNull(score, "score");
    }
}
