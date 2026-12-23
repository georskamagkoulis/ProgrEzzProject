package gr.skam.tutor.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * One week as it will be taught: the active timetable with the confirmed changes of that week.
 *
 * @param weekStart the Monday of the week
 * @param lessons the lessons that take place, at their times this week, in week order
 * @param makeUps the cancelled lessons made up at another time
 * @param moves the other lessons at another time than usual
 * @param notHeld the cancelled lessons that do not take place, at their usual times
 * @param cancellationsLeft how many more lessons can be cancelled this week
 * @param begunLessonIds the lessons whose time this week has come: they cannot be cancelled
 * @param canUndo whether there are changes this week, and all of them can still be taken back
 */
public record TeachingWeek(LocalDate weekStart, List<TimetableLesson> lessons,
        List<LessonChange> makeUps, List<LessonChange> moves, List<TimetableLesson> notHeld,
        int cancellationsLeft, List<Long> begunLessonIds, boolean canUndo) {

    /**
     * Keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a part or a list element is {@code null}
     */
    public TeachingWeek {
        Objects.requireNonNull(weekStart, "weekStart");
        lessons = List.copyOf(lessons);
        makeUps = List.copyOf(makeUps);
        moves = List.copyOf(moves);
        notHeld = List.copyOf(notHeld);
        begunLessonIds = List.copyOf(begunLessonIds);
    }
}
