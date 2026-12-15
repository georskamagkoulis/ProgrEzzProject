package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.TeacherTimeWindow;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
