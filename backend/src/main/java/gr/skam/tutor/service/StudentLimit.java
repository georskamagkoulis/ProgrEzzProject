package gr.skam.tutor.service;

import gr.skam.tutor.exception.FormFullException;
import gr.skam.tutor.repository.StudentRepository;

/** How many students a teacher may have, however they are added. */
final class StudentLimit {

    /** Far above a real teacher's, so that only someone flooding the application meets it. */
    static final int MAX_STUDENTS = 100;

    private StudentLimit() {
        // Static helper only.
    }

    /**
     * Fails if the teacher has no room for another student. The caller has locked the teacher's
     * row, so that no other is added meanwhile.
     *
     * @throws FormFullException if the teacher already has {@link #MAX_STUDENTS}
     */
    static void requireRoom(StudentRepository students, Long teacherId) {
        if (students.countByTeacherId(teacherId) >= MAX_STUDENTS) {
            throw new FormFullException(teacherId);
        }
    }
}
