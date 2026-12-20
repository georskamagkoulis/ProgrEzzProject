package gr.skam.tutor.service;

import java.util.function.Supplier;

import gr.skam.tutor.dto.AnswerLink;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Component;

/** Students' personal links: makes them, and finds whose each is. Needs a transaction. */
@Component
class AnswerLinks {

    private final StudentRepository students;
    private final TeacherRepository teachers;
    private final Secrets secrets;

    AnswerLinks(StudentRepository students, TeacherRepository teachers, Secrets secrets) {
        this.students = students;
        this.teachers = teachers;
        this.secrets = secrets;
    }

    /**
     * The student of a link and their teacher.
     *
     * @param teacherId the teacher
     * @param student the student, loaded in the current transaction
     */
    record Owner(Long teacherId, Student student) {
    }

    /** Gives a student a new link; saved with the student. */
    AnswerLink giveTo(Student student) {
        String token = secrets.newToken();
        student.answerLink(secrets.hashOfToken(token));
        return new AnswerLink(token);
    }

    /**
     * Replaces the link of one of the teacher's students. Under the lock: Hibernate writes every
     * column, so without it a change saved meanwhile would be undone, or would undo this one.
     */
    AnswerLink renew(Long teacherId, Long studentId) {
        Teachers.lock(teachers, teacherId);
        return giveTo(students.findByIdAndTeacherId(studentId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("student " + studentId)));
    }

    Owner find(String token) {
        String hash = secrets.hashOfToken(token);
        return new Owner(teacherOf(hash), studentOf(hash));
    }

    /** The same, after locking the teacher's row: the student is read as the lock finds them. */
    Owner lockAndFind(String token) {
        String hash = secrets.hashOfToken(token);
        Long teacherId = teacherOf(hash);
        Teachers.lock(teachers, teacherId);
        return new Owner(teacherId, studentOf(hash));
    }

    private Long teacherOf(String hash) {
        return students.findTeacherByAnswerTokenHash(hash).orElseThrow(unknownLink());
    }

    private Student studentOf(String hash) {
        return students.findByAnswerTokenHash(hash).orElseThrow(unknownLink());
    }

    private static Supplier<ResourceNotFoundException> unknownLink() {
        return () -> new ResourceNotFoundException("answer of this link");
    }
}
