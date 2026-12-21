package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.function.Predicate;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.StudentContact;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TeacherRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds a student or changes their answer: validate, check against the stored data, save. Runs
 * in the caller's transaction, and fails at once without one; see
 * {@link StudentService#register} for the contract.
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

    /**
     * Adds a student.
     *
     * @param problems what the caller already found wrong, to be reported together
     * @return the saved student
     */
    Student register(Long teacherId, StudentInput input, Problems problems) {
        // So that no subject is deleted between the check and the insert, and a double tap is
        // reported as a duplicate email.
        Teacher teacher = Teachers.lock(teachers, teacherId);
        problems.validate(validator, input);
        flagTakenEmail(problems, input, email ->
                students.existsByTeacherIdAndContactEmail(teacherId, email));
        StudentChecks.Resolved resolved = checks.resolve(problems, teacherId, input);

        Student student = new Student(teacher,
                new StudentContact(input.fullName(), input.email()), input.grade(),
                resolved.region(), Instant.now(clock));
        fill(student, input, resolved);
        return students.save(student);
    }

    /**
     * Replaces a student's answer with another, checked by the same rules. The region stays: a
     * lesson of the active timetable may be at the student's home, and a new region without
     * travel times would stop the teacher from cancelling any lesson.
     *
     * <p>The caller has locked the teacher's row, and only then loaded the student.
     *
     * @param problems what the caller already found wrong, to be reported together
     */
    void change(Long teacherId, Student student, StudentInput input, Problems problems) {
        problems.validate(validator, input);
        Long studentId = student.getId();
        flagTakenEmail(problems, input, email ->
                students.existsByTeacherIdAndContactEmailAndIdNot(teacherId, email, studentId));
        if (input.regionId() != null && !input.regionId().equals(student.getRegionId())) {
            problems.add("regionId", ProblemCode.CANNOT_CHANGE);
        }
        StudentChecks.Resolved resolved = checks.resolve(problems, teacherId, input);

        if (StudentInputs.of(student).equals(input)) {
            // The same answer again, such as a double tap, is no change to tell the teacher of.
            return;
        }
        student.startOver(new StudentContact(input.fullName(), input.email()), input.grade(),
                Teachers.require(teachers, teacherId).answerChanged());
        students.flush();
        fill(student, input, resolved);
    }

    private static void flagTakenEmail(Problems problems, StudentInput input,
            Predicate<String> isTaken) {
        String email = input.email();
        if (email != null && !email.isBlank() && isTaken.test(Emails.normalize(email))) {
            problems.add("email", ProblemCode.DUPLICATE);
        }
    }

    private static void fill(Student student, StudentInput input,
            StudentChecks.Resolved resolved) {
        for (int i = 0; i < resolved.subjects().size(); i++) {
            EnrollmentInput enrollment = input.enrollments().get(i);
            student.enrollIn(resolved.subjects().get(i), enrollment.lessonsPerWeek(),
                    enrollment.groupPreference());
        }
        for (int i = 0; i < resolved.preferences().size(); i++) {
            student.prefer(i + 1, resolved.preferences().get(i));
        }
        student.canMakeUpAt(resolved.makeup());
    }
}
