package gr.skam.tutor.engine;

/**
 * Lessons a student asked for that did not fit in the timetable.
 *
 * @param learnerId the student
 * @param subjectId the subject
 * @param missing how many of the student's weekly lessons of the subject are missing, at
 *                least 1
 */
public record UnplacedLesson(long learnerId, long subjectId, int missing) {
}
