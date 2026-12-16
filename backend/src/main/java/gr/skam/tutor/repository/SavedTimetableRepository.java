package gr.skam.tutor.repository;

import java.util.Optional;

import gr.skam.tutor.entity.SavedTimetable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores the timetables the engine built, with their lessons and gaps. */
public interface SavedTimetableRepository extends Repository<SavedTimetable, Long> {

    /**
     * Saves a new timetable with its lessons, seats and gaps.
     *
     * @param timetable the timetable; must not be {@code null}
     * @return the saved timetable, with its id
     */
    SavedTimetable save(SavedTimetable timetable);

    /** Sends the pending inserts and deletes to the database now, inside the transaction. */
    void flush();

    /**
     * Finds one of a teacher's timetables.
     *
     * @param id the timetable's id
     * @param teacherId the teacher's id
     * @return the timetable, or empty if there is none with that id or it is another teacher's
     */
    Optional<SavedTimetable> findByIdAndTeacherId(Long id, Long teacherId);

    /**
     * Tells whether a timetable is the teacher's, without loading it.
     *
     * @param id the timetable's id
     * @param teacherId the teacher's id
     * @return {@code true} if the teacher has a timetable with that id
     */
    boolean existsByIdAndTeacherId(Long id, Long teacherId);

    /**
     * Deletes a teacher's drafts: every timetable of theirs except the active one.
     *
     * <p>A bulk JPQL delete skips JPA's cascade: the database deletes the lessons, seats and
     * gaps ({@code on delete cascade}). Also flushes before and clears the persistence context
     * after, so no deleted timetable stays managed.
     *
     * @param teacherId the teacher's id
     * @return how many timetables were deleted
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from SavedTimetable t where t.teacher.id = :teacherId and t.id not in "
            + "(select a.timetableId from ActiveTimetable a where a.teacherId = :teacherId)")
    int deleteDrafts(@Param("teacherId") Long teacherId);
}
