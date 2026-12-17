package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.ForbiddenWindow;
import org.springframework.data.jpa.repository.JpaRepository;

/** Stores the times teachers forbade to students. */
public interface ForbiddenWindowRepository extends JpaRepository<ForbiddenWindow, Long> {

    /**
     * Returns all forbidden times of one teacher.
     *
     * @param teacherId the teacher's id
     * @return the forbidden times in the order they were made (ascending id)
     */
    List<ForbiddenWindow> findByTeacherIdOrderById(Long teacherId);
}
