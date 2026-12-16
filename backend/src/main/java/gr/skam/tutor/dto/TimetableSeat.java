package gr.skam.tutor.dto;

/**
 * A student in a lesson of the timetable.
 *
 * @param studentId the student
 * @param fullName the student's name
 * @param preferenceRank which of the student's preferences the lesson falls in: 1 for the
 *                       first choice
 */
public record TimetableSeat(Long studentId, String fullName, int preferenceRank) {
}
