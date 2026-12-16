package gr.skam.tutor.dto;

import java.util.List;

/**
 * A teacher's weekly timetable as the engine built it, saved.
 *
 * @param id the saved timetable's id, to make it the active one
 * @param lessons the lessons in week order, Monday first
 * @param gaps the lessons that did not fit; empty when every student got every lesson
 * @param provenBest {@code true} if the solver proved no better timetable exists;
 *                   {@code false} if it stopped at its time limit with the best it found
 */
public record Timetable(long id, List<TimetableLesson> lessons, List<TimetableGap> gaps,
        boolean provenBest) {

    /** Keeps unmodifiable copies of the lists. */
    public Timetable {
        lessons = List.copyOf(lessons);
        gaps = List.copyOf(gaps);
    }
}
