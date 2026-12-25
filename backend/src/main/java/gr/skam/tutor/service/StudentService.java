package gr.skam.tutor.service;

import java.util.Collection;
import java.util.List;

import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.exception.FormFullException;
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
     * <p>Students of one teacher are added one after the other: of two identical requests at
     * the same moment (a double tap on "Submit"), the second finds the email taken.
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
     * @throws FormFullException if the teacher has as many students as allowed
     */
    Long register(Long teacherId, StudentInput input);

    /**
     * Replaces a student's data with the teacher's correction, checked as in
     * {@link #register}. The teacher may also move the student to another region, which the
     * student cannot do from their personal link.
     *
     * <p>The active timetable stays as it is; the student is shown as changed after it, as
     * when they change their own answer. The same data again changes nothing.
     *
     * @param teacherId the teacher
     * @param studentId the student
     * @param input the student's data from now on; the order of preferences is their rank
     * @throws ResourceNotFoundException if the student does not exist or is another teacher's
     * @throws InvalidScheduleDataException listing every problem, as {@link #register} does;
     *         the student's own email is not taken
     */
    void update(Long teacherId, Long studentId, StudentInput input);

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
     * Deletes several students together, each as {@link #delete} does: all of them, or none if
     * something fails. An id that is not one of the teacher's students is skipped, so the same
     * request can be sent again when its answer was lost.
     *
     * @param teacherId the teacher
     * @param studentIds the students
     * @throws ResourceNotFoundException if the teacher does not exist
     */
    void deleteAll(Long teacherId, Collection<Long> studentIds);

    /**
     * Returns everything stored about a student, as {@link #register} takes it.
     *
     * @param teacherId the teacher
     * @param studentId the student
     * @return the student's data, first choice first
     * @throws ResourceNotFoundException if the student does not exist or is another teacher's
     */
    StudentInput details(Long teacherId, Long studentId);

    /**
     * Lists the teacher's students.
     *
     * @param teacherId the teacher
     * @return the students in Greek alphabetical order of name; empty for an unknown teacher
     */
    List<StudentSummary> list(Long teacherId);
}
