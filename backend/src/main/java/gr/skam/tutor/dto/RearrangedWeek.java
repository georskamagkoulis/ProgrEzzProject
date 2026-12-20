package gr.skam.tutor.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * One week of the active timetable after cancellations, with who changes and when. A proposal,
 * until the teacher confirms it; the active timetable stays as it is either way. The changes
 * are against the week as it stood, with whatever was confirmed for it earlier.
 *
 * @param weekStart the Monday of the week
 * @param before when each lesson took place until now, to be sent back with the confirmation
 * @param lessons the lessons of the week at their times this week, in week order, each with
 *                the id it has in the active timetable; without the cancelled lessons that are
 *                not made up
 * @param makeUps the cancelled lessons made up, in the order of their new times
 * @param moves the other lessons that change time, in the order of their new times
 * @param noMakeUp the cancelled lessons that were to be made up but found no time
 * @param provenBest {@code true} if the solver proved no better week exists
 */
public record RearrangedWeek(LocalDate weekStart, List<LessonTime> before,
        List<TimetableLesson> lessons, List<LessonChange> makeUps,
        List<LessonChange> moves, List<TimetableLesson> noMakeUp,
        boolean provenBest) {

    /**
     * Keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a part or a list element is {@code null}
     */
    public RearrangedWeek {
        Objects.requireNonNull(weekStart, "weekStart");
        before = List.copyOf(before);
        lessons = List.copyOf(lessons);
        makeUps = List.copyOf(makeUps);
        moves = List.copyOf(moves);
        noMakeUp = List.copyOf(noMakeUp);
    }
}
