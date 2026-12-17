package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * A time the teacher forbade to a student for a subject, ready to show.
 *
 * @param id the forbidden time, to allow it again
 * @param day the day
 * @param start the start of the forbidden time
 * @param end the end of the forbidden time; no lesson of the subject may overlap it
 * @param student the student's name
 * @param subject the subject's name
 */
public record ForbiddenTimeView(Long id, DayOfWeek day, LocalTime start, LocalTime end,
        String student, String subject) {
}
