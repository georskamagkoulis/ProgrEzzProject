package gr.skam.tutor.service;

import java.util.Objects;

import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.TeacherRepository;

/** Loads the teacher a request is about, the same way in every service. */
final class Teachers {

    private Teachers() {
        // Static helper only.
    }

    /**
     * Loads a teacher or fails.
     *
     * @throws NullPointerException if {@code teacherId} is {@code null}, a programming error
     * @throws ResourceNotFoundException if there is no teacher with this id
     */
    static Teacher require(TeacherRepository teachers, Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return teachers.findById(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("teacher " + teacherId));
    }
}
