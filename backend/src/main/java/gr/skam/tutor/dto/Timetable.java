package gr.skam.tutor.dto;

import java.util.List;
import java.util.Objects;

/**
 * A teacher's weekly timetable as the engine built it, saved.
 *
 * @param id the saved timetable's id, to make it the active one
 * @param lessons the lessons in week order, Monday first
 * @param gaps the lessons that did not fit; empty when every student got every lesson
 * @param provenBest {@code true} if the solver proved no better timetable exists;
 *                   {@code false} if it is only the best found: at the solver's time limit, or
 *                   without most lessons on the half hour, in a week with too many options
 * @param needsRebuild {@code true} if deleting a student or a subject after the build took a
 *                     lesson, or a student of a lesson, out of the timetable: it no longer
 *                     shows a real week, and the teacher should build again. Students who
 *                     were only in {@code gaps} do not count, nor do students registered or
 *                     durations changed after the build: those are in {@code changes}
 * @param changes how today's data differs from the data of the build, in the order of
 *                {@link ChangeReason}, at most one entry per reason; empty when nothing
 *                changed. A gentle sign: the timetable still holds, and building again would
 *                take the changes into account
 * @param wishesNotKept the teacher's wishes of today that its lessons do not keep
 */
public record Timetable(long id, List<TimetableLesson> lessons, List<TimetableGap> gaps,
        boolean provenBest, boolean needsRebuild, List<TimetableChange> changes,
        WishesNotKept wishesNotKept) {

    /**
     * Keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public Timetable {
        lessons = List.copyOf(lessons);
        gaps = List.copyOf(gaps);
        changes = List.copyOf(changes);
        Objects.requireNonNull(wishesNotKept, "wishesNotKept");
    }
}
