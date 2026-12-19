package gr.skam.tutor.dto;

/**
 * A student in a lesson of the timetable.
 *
 * @param studentId the student
 * @param fullName the student's name
 * @param preferenceRank which of the student's preferences the lesson falls in: 1 for the
 *                       first choice; 0, in a rearranged week only, for a lesson made up in
 *                       the student's spare hours, which have no rank
 */
public record TimetableSeat(Long studentId, String fullName, int preferenceRank) {
}
