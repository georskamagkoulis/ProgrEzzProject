package gr.skam.tutor.dto;

import java.time.Instant;

import gr.skam.tutor.entity.Grade;

/**
 * A student in the teacher's list.
 *
 * @param id the student's id
 * @param fullName the student's name
 * @param grade the school grade
 * @param region the region's name
 * @param changedSinceTimetable whether the student changed their answer after the data of the
 *                              active timetable was read, so that the timetable does not know;
 *                              {@code false} without an active timetable
 * @param emailConfirmed whether the student confirmed that the email they have now is theirs;
 *                       until then nothing about their lessons is sent to it
 * @param addedAt when the student was added
 * @param fromForm whether the student was added by filling in the form, and not by the teacher
 * @param inTimetable whether the student has a lesson in the active timetable
 */
public record StudentSummary(Long id, String fullName, Grade grade, String region,
        boolean changedSinceTimetable, boolean emailConfirmed, Instant addedAt,
        boolean fromForm, boolean inTimetable) {
}
