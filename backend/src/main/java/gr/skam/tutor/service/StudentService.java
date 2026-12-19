package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/**
 * A teacher's students, their subjects, their time preferences and their spare hours.
 *
 * <p>Every argument must be non-null; a {@code null} is a programming error and throws
 * {@link NullPointerException}.
 */
public interface StudentService {

    /**
     * Adds a student with their subjects, ranked preferences and hours for lessons made up.
     *
     * <p>The email check runs before the insert, so two identical requests at the same moment
     * (a double tap on "Submit") can both pass it. The database's unique constraint then
     * refuses the second insert with a {@code DataIntegrityViolationException}, which the API
     * must turn into a DUPLICATE answer outside the transaction: in PostgreSQL a failed
     * statement aborts the whole transaction, so it cannot be handled in here.
     *
     * @param teacherId the teacher
     * @param input the student's data; the order of preferences is their rank
     * @return the new student's id
     * @throws ResourceNotFoundException if the teacher does not exist
     * @throws InvalidScheduleDataException listing every problem: invalid fields, email
     *         already used by another of the teacher's students, unknown region, unknown or
     *         repeated subject, preferences that overlap each other, fall outside the offered
     *         hours or are shorter than the shortest lesson, and the same for the windows
     *         for lessons made up, which must lie inside the teacher's spare hours
     */
    Long register(Long teacherId, StudentInput input);

    /**
     * Deletes a student with their subjects and preferences (GDPR erasure).
     *
     * <p>Also deletes their forbidden times and every lock they are in, whole: a locked group
     * without one of its students is another lesson. Deleting a lock counts as a change of the
     * teacher's locks, so an alternative of an earlier build is refused.
     *
     * @param teacherId the teacher
     * @param studentId the student
     * @throws ResourceNotFoundException if the student does not exist or is another teacher's
     */
    void delete(Long teacherId, Long studentId);

    /**
     * Lists the teacher's students.
     *
     * @param teacherId the teacher
     * @return the students in Greek alphabetical order of name; empty for an unknown teacher
     */
    List<StudentSummary> list(Long teacherId);
}
