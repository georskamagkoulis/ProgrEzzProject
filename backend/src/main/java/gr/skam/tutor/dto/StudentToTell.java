package gr.skam.tutor.dto;

/**
 * A student who does not know their weekly hours yet.
 *
 * @param id the student's id
 * @param fullName the student's name
 * @param hasLessons {@code false} for a student who was told hours before, and has no lesson in
 *                   the timetable in use
 */
public record StudentToTell(Long id, String fullName, boolean hasLessons) {
}
