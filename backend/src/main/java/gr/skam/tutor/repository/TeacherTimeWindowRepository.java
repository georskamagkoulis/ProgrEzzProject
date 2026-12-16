package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.TeacherTimeWindow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores the weekly time windows of teachers. */
public interface TeacherTimeWindowRepository extends JpaRepository<TeacherTimeWindow, Long> {

    /**
     * Returns all windows of one teacher, of every kind.
     *
     * @param teacherId the teacher's id
     * @return the windows in week order: Monday first, then by start time
     */
    @Query("""
            select w from TeacherTimeWindow w
            where w.teacher.id = :teacherId
            order by w.interval.day, w.interval.start
            """)
    List<TeacherTimeWindow> findInWeekOrder(@Param("teacherId") Long teacherId);

    /**
     * Deletes all windows of one teacher at once, before a new week is saved.
     *
     * <p>A bulk JPQL delete runs immediately, unlike {@code deleteAll}, which Hibernate would
     * run after the inserts of the new week at flush time.
     *
     *
     * <p>Also clears the persistence context, so no entity read earlier in the transaction
     * stays managed after its row is gone. Entities loaded before the call are detached:
     * load them again, or take a reference, if they are still needed.
     * @param teacherId the teacher's id
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TeacherTimeWindow w where w.teacher.id = :teacherId")
    void deleteByTeacherId(@Param("teacherId") Long teacherId);
}
