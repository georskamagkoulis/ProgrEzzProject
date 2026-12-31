package gr.skam.tutor.service;

import java.util.Optional;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.exception.RebuildNeededException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/** The teacher's choice among the timetables the engine built. */
public interface TimetableService {

    /**
     * Makes one of the teacher's saved timetables the one used for the year, in place of the
     * earlier choice. The earlier active timetable becomes a draft, deleted at the next build,
     * and the changes confirmed for single weeks of it are lost. A region of its lessons that
     * the teacher removed meanwhile is one of theirs again.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param timetableId a draft or the active timetable; choosing the active one again
     *                    changes nothing
     * @throws NullPointerException if an argument is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown, or there is no such
     *         timetable or it is another teacher's; the choice stays as it was
     * @throws RebuildNeededException if the timetable needs rebuilding and is not the active
     *         one: the teacher must accept it first, with {@link #activate(Long, Long, boolean)}
     */
    void activate(Long teacherId, Long timetableId);

    /**
     * Makes one of the teacher's saved timetables the one used for the year, as
     * {@link #activate(Long, Long)} does, and says whether the teacher accepts one that needs
     * rebuilding: a deletion took lessons or students out of it.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param timetableId a draft or the active timetable; choosing the active one again
     *                    changes nothing, whether it needs rebuilding or not
     * @param rebuildAccepted whether the teacher accepts a timetable that needs rebuilding
     * @throws NullPointerException if {@code teacherId} or {@code timetableId} is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown, or there is no such
     *         timetable or it is another teacher's; the choice stays as it was
     * @throws RebuildNeededException if the timetable needs rebuilding and the teacher did not
     *         accept it; the choice stays as it was
     */
    void activate(Long teacherId, Long timetableId, boolean rebuildAccepted);

    /**
     * Returns the timetable the teacher uses, with today's names.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the active timetable; empty if the teacher has not chosen one, or is unknown
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    Optional<Timetable> active(Long teacherId);
}
