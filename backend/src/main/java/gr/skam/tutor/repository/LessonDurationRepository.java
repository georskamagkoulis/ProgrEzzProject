package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.LessonDuration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores the lesson length rules of teachers. */
public interface LessonDurationRepository extends JpaRepository<LessonDuration, Long> {

    /**
     * Returns one teacher's duration rules.
     *
     * @param teacherId the teacher's id
     * @return the rules, from one student upwards
     */
    List<LessonDuration> findByTeacherIdOrderByGroupSizeAsc(Long teacherId);

    /**
     * Deletes all rules of one teacher at once, before new ones are saved.
     *
     * <p>Must run before the inserts: a group size is unique per teacher, and Hibernate would
     * otherwise insert the new rules before deleting the old ones. A bulk JPQL delete runs
     * immediately.
     *
     *
     * <p>Also clears the persistence context, so no entity read earlier in the transaction
     * stays managed after its row is gone. Entities loaded before the call are detached:
     * load them again, or take a reference, if they are still needed.
     * @param teacherId the teacher's id
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from LessonDuration d where d.teacher.id = :teacherId")
    void deleteByTeacherId(@Param("teacherId") Long teacherId);
}
