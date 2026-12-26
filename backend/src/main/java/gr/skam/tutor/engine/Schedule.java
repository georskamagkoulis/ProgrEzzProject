package gr.skam.tutor.engine;

import java.util.List;
import java.util.Objects;

/**
 * A weekly timetable built by the engine.
 *
 * @param lessons the lessons, in week order
 * @param unplaced the lessons that did not fit, by student id then subject id; empty when
 *                 every student got every lesson
 * @param score the cost under each weight
 * @param provenBest {@code true} if the solver proved, for every weight in turn, that no
 *                   better timetable exists; {@code false} if it ran out of time first, or
 *                   too many options left out lessons on the half hour, and this is the best
 *                   it found
 * @param setAsideLocks the teacher's locks this timetable does not keep, each with why, in
 *                      week order; empty when it keeps them all
 */
public record Schedule(List<PlacedLesson> lessons, List<UnplacedLesson> unplaced, Score score,
        boolean provenBest, List<LockConflict> setAsideLocks) {

    /**
     * Keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a list or {@code score} is {@code null}
     */
    public Schedule {
        lessons = List.copyOf(lessons);
        unplaced = List.copyOf(unplaced);
        Objects.requireNonNull(score, "score");
        setAsideLocks = List.copyOf(setAsideLocks);
    }
}
