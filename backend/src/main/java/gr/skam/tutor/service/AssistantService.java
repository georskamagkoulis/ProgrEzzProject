package gr.skam.tutor.service;

import gr.skam.tutor.dto.AdjustmentList;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.TimetablesChangedException;

/**
 * The teacher's adjustment assistant: locks lessons in place and forbids times, for every
 * build until removed.
 *
 * <p>Nothing is solved here: a change holds from the next "build timetable" on. Every change
 * counts as one for the timetables already built, so "one more alternative" of them is
 * refused. Lessons are named by their id in a saved timetable (draft or active), so the
 * students and subjects of an adjustment always come from the teacher's own data.
 */
public interface AssistantService {

    /**
     * Locks a lesson of a saved timetable: every build keeps it exactly as it is, the same
     * time, students and home. Times forbidden to its students for its subject that overlap it
     * are allowed again, the latest wish winning. Locking an already locked lesson changes
     * nothing.
     *
     * @param teacherId the teacher
     * @param lessonId a lesson of one of the teacher's saved timetables
     * @return the id of the lock
     * @throws ResourceNotFoundException if the teacher does not exist, or the lesson does not
     *         exist or is another teacher's
     * @throws TimetablesChangedException if a student of the lesson was erased since it was
     *         built: the lesson is no longer the one shown
     */
    Long lock(Long teacherId, Long lessonId);

    /**
     * Forbids the time of a lesson to each of its students, for its subject: no build places
     * a lesson of that subject for them that overlaps it. Locks it would break (the same
     * subject, an overlapping time, one of the students) are removed. Already forbidden times
     * are not repeated. A lesson that lost a student since it was built is forbidden to the
     * students still in it.
     *
     * @param teacherId the teacher
     * @param lessonId a lesson of one of the teacher's saved timetables
     * @throws ResourceNotFoundException if the teacher does not exist, or the lesson does not
     *         exist or is another teacher's
     */
    void forbid(Long teacherId, Long lessonId);

    /**
     * Removes a lock.
     *
     * @param teacherId the teacher
     * @param lockId the lock, as {@link #list} gives it
     * @throws ResourceNotFoundException if the teacher does not exist, or the lock does not
     *         exist or is another teacher's
     */
    void unlock(Long teacherId, Long lockId);

    /**
     * Allows a forbidden time again.
     *
     * @param teacherId the teacher
     * @param forbiddenId the forbidden time, as {@link #list} gives it
     * @throws ResourceNotFoundException if the teacher does not exist, or the forbidden time
     *         does not exist or is another teacher's
     */
    void allow(Long teacherId, Long forbiddenId);

    /**
     * Removes every lock and forbidden time of the teacher. With none, changes nothing.
     *
     * @param teacherId the teacher
     * @throws ResourceNotFoundException if the teacher does not exist
     */
    void clear(Long teacherId);

    /**
     * Lists the teacher's locks and forbidden times, with names.
     *
     * @param teacherId the teacher
     * @return both lists in the order they were made; empty for an unknown teacher
     */
    AdjustmentList list(Long teacherId);
}
