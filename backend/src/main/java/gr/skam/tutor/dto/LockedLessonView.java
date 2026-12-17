package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * A lesson the teacher locked, ready to show.
 *
 * @param id the lock, to unlock it
 * @param day the day
 * @param start the start time
 * @param end the end time
 * @param subject the subject's name
 * @param host the name of the student at whose home the lesson takes place
 * @param region the region of the lesson, as it was when locked
 * @param students the names of the students in it, host included, in the order of their ids
 */
public record LockedLessonView(Long id, DayOfWeek day, LocalTime start, LocalTime end,
        String subject, String host, String region, List<String> students) {

    /** Keeps an unmodifiable copy of the students. */
    public LockedLessonView {
        students = List.copyOf(students);
    }
}
