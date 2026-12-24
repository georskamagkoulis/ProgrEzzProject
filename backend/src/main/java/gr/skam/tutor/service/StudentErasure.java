package gr.skam.tutor.service;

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
 * Erases a student (GDPR), in the caller's transaction: without one it fails at once, as the
 * row lock and the deletions must be committed together.
 *
 * <p>The database deletes the student's subjects, preferences, seats, forbidden times, emails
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

    void erase(Long teacherId, Long studentId) {
        // The row lock orders this after any change of the adjustments, so the count is exact.
        Teacher teacher = Teachers.lock(teachers, teacherId);
        Student student = students.findByIdAndTeacherId(studentId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("student " + studentId));
        List<LockedLesson> theirLocks = locks.findByTeacherIdOrderById(teacherId).stream()
                .filter(lock -> lock.includes(studentId))
                .toList();
        // Locks first: Hibernate deletes in the order it is asked, and the database deletes the
        // locks at the student's home with the student, so the other order would find them gone.
        if (!theirLocks.isEmpty()) {
            locks.deleteAll(theirLocks);
            teacher.adjustmentsChanged();
        }
        students.delete(student);
    }
}
