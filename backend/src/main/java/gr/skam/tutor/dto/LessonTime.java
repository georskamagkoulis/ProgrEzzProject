package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * When a lesson takes place in one week, as the teacher saw it. Sent back to confirm a
 * proposal ({@link SeenWeek}); anything missing or wrong simply does not match it.
 *
 * @param lessonId the lesson's id in the active timetable
 * @param day its day that week
 * @param start its start time that week
 * @param end its end time that week
 */
public record LessonTime(Long lessonId, DayOfWeek day, LocalTime start, LocalTime end) {
}
