package gr.skam.tutor.repository;

import java.util.Optional;

import gr.skam.tutor.entity.SavedLesson;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Reads single lessons of saved timetables; they are written with their timetable. */
public interface SavedLessonRepository extends Repository<SavedLesson, Long> {

    /**
     * Finds a lesson of one of a teacher's saved timetables.
     *
     * @param id the lesson's id
     * @param teacherId the teacher's id
     * @return the lesson, or empty if there is none with that id or it is another teacher's
     */
    Optional<SavedLesson> findByIdAndTimetableTeacherId(Long id, Long teacherId);

    /**
     * Tells whether a timetable the teacher can see has a lesson in a region: the active one,
     * or one of the latest build. A timetable that was active before stays saved until the next
     * build, but no longer counts.
     *
     * @param teacherId the teacher's id
     * @param regionId the region's id
     * @return {@code true} if a lesson was placed there, even if its host has moved since
     */
    @Query("""
            select count(l) > 0 from SavedLesson l join l.timetable t
            where t.teacher.id = :teacherId and l.home.regionId = :regionId
            and (t.id in (select a.timetableId from ActiveTimetable a
                          where a.teacherId = :teacherId)
                 or coalesce(t.alternativeOf, t.id) =
                         (select max(best.id) from SavedTimetable best
                          where best.teacher.id = :teacherId and best.alternativeOf is null))
            """)
    boolean existsInRegion(@Param("teacherId") Long teacherId, @Param("regionId") Long regionId);
}
