package gr.skam.tutor.engine;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Everything the engine needs to rearrange one week of the active timetable after
 * cancellations. Immutable.
 *
 * @param week the teacher's data as it is now: offered hours, students and their preferences,
 *             travel, the tutoring school and forbidden times (locks and wishes are for
 *             builds and are ignored here, and so are the lesson lengths: each lesson keeps its
 *             own)
 * @param timetable the lessons of the week as it stands: those of the active timetable, with
 *                  the changes already made this week
 * @param cancellations the cancelled lessons, each one of {@code timetable}, no lesson twice
 * @param makeupHours the spare hours of the teacher and the students, only for the lessons
 *                    made up
 * @param now the moment the week is changed, when it has already begun: nothing that starts
 *            at or before it moves; empty when the week has not begun
 */
public record WeekChange(ScheduleProblem week, List<PlacedLesson> timetable,
        List<Cancellation> cancellations, MakeupHours makeupHours,
        Optional<WeekMoment> now) {

    /**
     * Checks the change and keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a part or a list element is {@code null}
     * @throws IllegalArgumentException if a cancelled lesson is not in the timetable, is
     *         cancelled twice, or starts at or before {@code now}
     */
    public WeekChange {
        Objects.requireNonNull(week, "week");
        timetable = List.copyOf(timetable);
        cancellations = List.copyOf(cancellations);
        Objects.requireNonNull(makeupHours, "makeupHours");
        Objects.requireNonNull(now, "now");
        checkCancellations(timetable, cancellations, now);
    }

    /** The first slot a lesson may start in and still move; 0 when the week has not begun. */
    int firstFreeSlot() {
        return firstFreeSlot(now);
    }

    private static int firstFreeSlot(Optional<WeekMoment> now) {
        return now.map(WeekMoment::firstFreeSlot).orElse(0);
    }

    private static void checkCancellations(List<PlacedLesson> timetable,
            List<Cancellation> cancellations, Optional<WeekMoment> now) {
        int firstFree = firstFreeSlot(now);
        Set<PlacedLesson> seen = new HashSet<>();
        for (Cancellation cancellation : cancellations) {
            PlacedLesson lesson = cancellation.lesson();
            if (!timetable.contains(lesson)) {
                throw new IllegalArgumentException("not a lesson of the timetable: " + lesson);
            }
            if (!seen.add(lesson)) {
                throw new IllegalArgumentException("cancelled twice: " + lesson);
            }
            if (lesson.time().startSlot() < firstFree) {
                throw new IllegalArgumentException("already begun: " + lesson);
            }
        }
    }
}
