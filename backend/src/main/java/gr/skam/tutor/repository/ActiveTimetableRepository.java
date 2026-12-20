package gr.skam.tutor.repository;

import java.util.Optional;

import gr.skam.tutor.entity.ActiveTimetable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores which saved timetable each teacher uses. */
public interface ActiveTimetableRepository extends Repository<ActiveTimetable, Long> {

    /**
     * Finds a teacher's choice.
     *
     * @param teacherId the teacher's id
     * @return the choice, or empty if the teacher has not made a timetable active
     */
    Optional<ActiveTimetable> findById(Long teacherId);

    /**
     * Saves a teacher's first choice; later changes go through
     * {@link ActiveTimetable#switchTo}.
     * The id is assigned, not generated, so Spring Data treats the choice as existing and
     * merges it: one extra select, and the managed copy is the one returned.
     *
     * @param active the choice; must not be {@code null}
     * @return the saved choice
     */
    ActiveTimetable save(ActiveTimetable active);

    /**
     * Finds which answers of the students a teacher's active timetable knows.
     *
     * @param teacherId the teacher's id
     * @return the teacher's answers version it was built with; empty without an active
     *         timetable
     */
    @Query("select t.stamp.answersVersion from SavedTimetable t, ActiveTimetable a "
            + "where a.teacherId = :teacherId and t.id = a.timetableId")
    Optional<Integer> findAnswersVersion(@Param("teacherId") Long teacherId);
}
