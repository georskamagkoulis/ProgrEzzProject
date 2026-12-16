package gr.skam.tutor.dto;

/**
 * Lessons a student asked for that did not fit in the timetable.
 *
 * @param studentId the student
 * @param fullName the student's name
 * @param subject the subject's name
 * @param missingLessons how many of the student's weekly lessons of the subject are missing
 */
public record TimetableGap(Long studentId, String fullName, String subject,
        int missingLessons) {
}
