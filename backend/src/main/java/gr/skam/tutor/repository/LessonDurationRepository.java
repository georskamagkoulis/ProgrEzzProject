package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.LessonDuration;
import org.springframework.data.jpa.repository.JpaRepository;

/** Stores the lesson length rules of teachers. */
public interface LessonDurationRepository extends JpaRepository<LessonDuration, Long> {

    /**
     * Returns one teacher's duration rules.
     *
     * @param teacherId the teacher's id
     * @return the rules, from one student upwards
     */
    List<LessonDuration> findByTeacherIdOrderByGroupSizeAsc(Long teacherId);
}
