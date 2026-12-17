package gr.skam.tutor.repository;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.entity.LockedLesson;
import org.springframework.data.jpa.repository.JpaRepository;

/** Stores the lessons teachers locked. */
public interface LockedLessonRepository extends JpaRepository<LockedLesson, Long> {

    /**
     * Returns all locks of one teacher.
     *
     * @param teacherId the teacher's id
     * @return the locks in the order they were made (ascending id), so the engine always gets
     *         them in the same order
     */
    List<LockedLesson> findByTeacherIdOrderById(Long teacherId);

    /**
     * Finds one lock of a teacher.
     *
     * @param id the lock's id
     * @param teacherId the teacher's id
     * @return the lock, or empty if there is none with that id or it is another teacher's
     */
    Optional<LockedLesson> findByIdAndTeacherId(Long id, Long teacherId);
}
