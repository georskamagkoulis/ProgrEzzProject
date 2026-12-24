package gr.skam.tutor.dto;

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
 */
public record StudentSummary(Long id, String fullName, Grade grade, String region,
        boolean changedSinceTimetable, boolean emailConfirmed) {
}
