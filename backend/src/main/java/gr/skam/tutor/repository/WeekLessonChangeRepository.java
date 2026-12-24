package gr.skam.tutor.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import gr.skam.tutor.entity.WeekLessonChange;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Stores how single weeks differ from a timetable. The lesson ids passed in must come from the
 * teacher's own timetable: nothing here checks whose they are.
 */
public interface WeekLessonChangeRepository extends Repository<WeekLessonChange, Long> {

    /**
     * Returns the changes of some lessons in one week.
     *
     * @param weekStart the Monday of the week
     * @param lessonIds the lessons of a saved timetable
     * @return the changes, in no particular order; none for a lesson that takes place as usual
     */
    List<WeekLessonChange> findByWeekStartAndLessonIdIn(LocalDate weekStart,
            Collection<Long> lessonIds);

    /**
     * Finds the weeks in which the timetable a teacher uses has changes.
     *
     * @param teacherId the teacher
     * @param from the Monday of the first week to look at
     * @return the Mondays, each once, in no particular order
     */
    @Query("select distinct c.weekStart from WeekLessonChange c, SavedLesson l, ActiveTimetable a "
            + "where l.id = c.lessonId and l.timetable.id = a.timetableId "
            + "and a.teacherId = :teacherId and c.weekStart >= :from")
    List<LocalDate> findWeeksInUse(@Param("teacherId") Long teacherId,
            @Param("from") LocalDate from);

    /**
     * Saves new changes.
     *
     * @param changes the changes; at most one per lesson and week
     * @return the saved changes
     */
    List<WeekLessonChange> saveAll(Iterable<WeekLessonChange> changes);

    /** Sends the pending inserts to the database now, inside the transaction. */
    void flush();

    /**
     * Deletes the changes of some lessons in one week, at once in the database.
     *
     * @param weekStart the Monday of the week
     * @param lessonIds the lessons of a saved timetable
     * @return how many changes were deleted
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from WeekLessonChange c where c.weekStart = :weekStart "
            + "and c.lessonId in :lessonIds")
    int deleteWeek(@Param("weekStart") LocalDate weekStart,
            @Param("lessonIds") Collection<Long> lessonIds);

    /**
     * Deletes the changes of every week of a timetable, at once in the database.
     *
     * @param timetableId the saved timetable
     * @return how many changes were deleted
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from WeekLessonChange c where c.lessonId in "
            + "(select l.id from SavedLesson l where l.timetable.id = :timetableId)")
    int deleteByTimetable(@Param("timetableId") Long timetableId);
}
