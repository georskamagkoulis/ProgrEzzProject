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

    /**
     * Loads a teacher and locks their row until the transaction ends. Every change that must not
     * run at the same time as another of the same teacher (a build saving its drafts, an
     * activation, a change of the adjustments, a student added or erased, a student's answer or
     * link changed, the form opened or closed, a subject added or deleted, a region
     * added, renamed or removed, hours, lesson lengths,
     * travel times or wishes replaced, a week confirmed or undone, the hours or the changes of a
     * week sent to the students, a sign-in code made or tried) takes this lock first, and nothing
     * else before it, so two of them always wait in the same order and never deadlock.
     *
     * @throws NullPointerException if {@code teacherId} is {@code null}, a programming error
     * @throws ResourceNotFoundException if there is no teacher with this id
     */
    static Teacher lock(TeacherRepository teachers, Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return teachers.lockById(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("teacher " + teacherId));
    }
}
