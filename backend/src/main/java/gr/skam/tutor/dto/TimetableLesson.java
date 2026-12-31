package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

/**
 * A lesson of the timetable, ready to show to the teacher.
 *
 * @param id the lesson, to lock or forbid it
 * @param day the day
 * @param start the start time
 * @param end the end time
 * @param subject the subject's name
 * @param host the name of the student at whose home the lesson takes place
 * @param region the host's region
 * @param students the students in the lesson, host included
 */
public record TimetableLesson(Long id, DayOfWeek day, LocalTime start, LocalTime end,
        String subject, String host, String region, List<TimetableSeat> students) {

    /** Monday first, each day in order of time. */
    public static final Comparator<TimetableLesson> WEEK_ORDER = Comparator
            .comparing(TimetableLesson::day)
            .thenComparing(TimetableLesson::start);

    /** Keeps an unmodifiable copy of the students. */
    public TimetableLesson {
        students = List.copyOf(students);
    }
}
