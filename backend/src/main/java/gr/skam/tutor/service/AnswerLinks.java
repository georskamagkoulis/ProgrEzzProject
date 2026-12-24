package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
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
    private final Clock clock;

    AnswerLinks(StudentRepository students, TeacherRepository teachers, Secrets secrets,
            Clock clock) {
        this.students = students;
        this.teachers = teachers;
        this.secrets = secrets;
        this.clock = clock;
    }

    /**
     * The student of a link and their teacher.
     *
     * @param teacherId the teacher
     * @param student the student, loaded in the current transaction
     */
    record Owner(Long teacherId, Student student) {
    }

    /** Gives a student a new link, for the teacher to hand over; saved with the student. */
    AnswerLink giveTo(Student student) {
        return newLink(student, false);
    }

    /** The same, for an email to the student: the caller must show the link to nobody else. */
    AnswerLink emailTo(Student student) {
        return newLink(student, true);
    }

    private AnswerLink newLink(Student student, boolean mailed) {
        String token = secrets.newToken();
        student.answerLink(secrets.hashOfToken(token), mailed);
        return new AnswerLink(token);
    }

    /**
     * Finds one of the teacher's students, to replace their link. Under the lock: Hibernate
     * writes every column, so without it a change saved meanwhile would be undone, or would
     * undo this one.
     */
    Student lockStudent(Long teacherId, Long studentId) {
        Teachers.lock(teachers, teacherId);
        return students.findByIdAndTeacherId(studentId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("student " + studentId));
    }

    /** Confirms the email of the student of a link, if the link was emailed. */
    void confirmEmail(String token) {
        lockAndFind(token).student().confirmEmail(Instant.now(clock));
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
        return students.findByLinkTokenHash(hash).orElseThrow(unknownLink());
    }

    private static Supplier<ResourceNotFoundException> unknownLink() {
        return () -> new ResourceNotFoundException("answer of this link");
    }
}
