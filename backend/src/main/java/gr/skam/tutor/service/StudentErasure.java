package gr.skam.tutor.service;

import java.util.Collection;
import java.util.List;

import gr.skam.tutor.entity.LockedLesson;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.LockedLessonRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Erases students (GDPR), in the caller's transaction: without one it fails at once, as the
 * row lock and the deletions must be committed together.
 *
 * <p>The database deletes each student's subjects, preferences, seats, forbidden times, emails
 * not sent yet and what they were told by email, and the locks at their home. A lock where the
 * student is only a member would be left with one student less, a lesson of another length that
 * fits nowhere, so every lock the student is in is deleted here, whole, and counted as a change
 * of the teacher's adjustments.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class StudentErasure {

    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final LockedLessonRepository locks;

    StudentErasure(TeacherRepository teachers, StudentRepository students,
            LockedLessonRepository locks) {
        this.teachers = teachers;
        this.students = students;
        this.locks = locks;
    }

    /**
     * Erases one student.
     *
     * @throws ResourceNotFoundException if the student does not exist or is another teacher's
     */
    void erase(Long teacherId, Long studentId) {
        // The row lock orders this after any change of the adjustments, so the count is exact.
        Teacher teacher = Teachers.lock(teachers, teacherId);
        Student student = students.findByIdAndTeacherId(studentId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("student " + studentId));
        erase(teacher, List.of(student));
    }

    /**
     * Erases the students with these ids. An id that is not one of the teacher's students is
     * skipped: they may have been erased by a first request whose answer was lost.
     */
    void eraseAll(Long teacherId, Collection<Long> studentIds) {
        Teacher teacher = Teachers.lock(teachers, teacherId);
        erase(teacher, students.findByTeacherIdAndIdIn(teacherId, studentIds));
    }

    private void erase(Teacher teacher, List<Student> erased) {
        List<LockedLesson> theirLocks = locks.findByTeacherIdOrderById(teacher.getId()).stream()
                .filter(lock -> erased.stream().map(Student::getId).anyMatch(lock::includes))
                .toList();
        // Locks first: Hibernate deletes in the order it is asked, and the database deletes the
        // locks at the student's home with the student, so the other order would find them gone.
        if (!theirLocks.isEmpty()) {
            locks.deleteAll(theirLocks);
            teacher.adjustmentsChanged();
        }
        students.deleteAll(erased);
    }
}
