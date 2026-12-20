package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.StudentContact;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TeacherRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds a student: validate, check against the stored data, save. Runs in the caller's
 * transaction, and fails at once without one; see {@link StudentService#register} for the contract.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class StudentRegistration {

    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final StudentChecks checks;
    private final Validator validator;
    private final Clock clock;

    StudentRegistration(TeacherRepository teachers, StudentRepository students,
            StudentChecks checks, Validator validator, Clock clock) {
        this.teachers = teachers;
        this.students = students;
        this.checks = checks;
        this.validator = validator;
        this.clock = clock;
    }

    Long register(Long teacherId, StudentInput input) {
        // So that no subject is deleted between the check and the insert, and a double tap is
        // reported as a duplicate email.
        Teacher teacher = Teachers.lock(teachers, teacherId);
        Problems problems = new Problems();
        problems.validate(validator, input);
        StudentChecks.Resolved resolved = checks.resolve(problems, teacherId, input);

        Student student = new Student(teacher,
                new StudentContact(input.fullName(), input.email()), input.grade(),
                resolved.region(), Instant.now(clock));
        for (int i = 0; i < resolved.subjects().size(); i++) {
            EnrollmentInput enrollment = input.enrollments().get(i);
            student.enrollIn(resolved.subjects().get(i), enrollment.lessonsPerWeek(),
                    enrollment.groupPreference());
        }
        for (int i = 0; i < resolved.preferences().size(); i++) {
            student.prefer(i + 1, resolved.preferences().get(i));
        }
        student.canMakeUpAt(resolved.makeup());
        return students.save(student).getId();
    }
}
