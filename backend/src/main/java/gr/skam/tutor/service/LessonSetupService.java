package gr.skam.tutor.service;

import java.util.OptionalInt;

import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.SubjectInUseException;

/**
 * A teacher's lesson lengths and subjects.
 *
 * <p>Every argument must be non-null; a {@code null} is a programming error and throws
 * {@link NullPointerException}.
 */
public interface LessonSetupService {

    /**
     * Replaces the teacher's lesson length rules.
     *
     * <p>Students' preferences are kept even if they become shorter than a lesson; find them
     * with {@link ReadinessService#check}.
     *
     * @param teacherId the teacher
     * @param input one rule per group size
     * @throws ResourceNotFoundException if the teacher does not exist
     * @throws InvalidScheduleDataException if a rule is missing a value, is out of range, not
     *         in 15-minute steps, repeats a group size, or the sizes do not run 1, 2, 3...
     */
    void replaceDurations(Long teacherId, DurationsInput input);

    /**
     * Returns the length of the teacher's shortest lesson, the least time a student's
     * preferred window must give.
     *
     * @param teacherId the teacher
     * @return the minutes, or empty if the teacher has not set lesson lengths yet
     */
    OptionalInt shortestLessonMinutes(Long teacherId);

    /**
     * Adds a subject.
     *
     * @param teacherId the teacher
     * @param input the subject's name
     * @return the new subject's id
     * @throws ResourceNotFoundException if the teacher does not exist
     * @throws InvalidScheduleDataException if the name is blank, too long or already used
     */
    Long addSubject(Long teacherId, SubjectInput input);

    /**
     * Deletes a subject that no student takes.
     *
     * <p>Locks the subject first, so a student enrolled at the same moment is either counted
     * or refused by the database; never silently removed.
     *
     * @param teacherId the teacher
     * @param subjectId the subject
     * @throws ResourceNotFoundException if the subject does not exist or is another teacher's
     * @throws SubjectInUseException if students still take it; nothing is deleted
     */
    void deleteSubject(Long teacherId, Long subjectId);
}
