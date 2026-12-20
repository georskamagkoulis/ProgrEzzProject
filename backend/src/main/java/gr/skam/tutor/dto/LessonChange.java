package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * A lesson that takes place at another time, for one week only.
 *
 * @param lesson the lesson at its earlier time, with the students to tell
 *               (in a {@link RearrangedWeek} the time it had until now, in a
 *               {@link TeachingWeek} its usual one)
 * @param day its day this week
 * @param start its start time this week
 * @param end its end time this week
 */
public record LessonChange(TimetableLesson lesson, DayOfWeek day, LocalTime start,
        LocalTime end) {
}
