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
import gr.skam.tutor.exception.ResourceNotFoundException;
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
     * Adds a student; an email already a student's is reported with every other problem.
     *
     * @param problems what the caller already found wrong, to be reported together
     * @return the saved student
     */
    Student register(Long teacherId, StudentInput input, Problems problems) {
        // So that no subject is deleted between the check and the insert, and a double tap is
        // reported as a duplicate email.
        Teacher teacher = Teachers.lock(teachers, teacherId);
        problems.validate(validator, input);
        if (isTaken(input.email(), email -> students.existsByTeacherIdAndContactEmail(
                teacherId, email))) {
            problems.add("email", ProblemCode.DUPLICATE);
        }
        return save(teacher, input, checks.resolve(problems, teacherId, input));
    }

    /**
     * Adds a student who filled in the form, and records the confirmation. The email is
     * checked last, by {@code checkEmail}, only when nothing else is wrong: an answer refused
     * anyway must not tell whether an email is a student's.
     *
     * @param problems what the caller already found wrong, to be reported together
     * @param checkEmail checks the email, with the teacher's row locked; may throw
     * @return the saved student
     */
    Student registerFromForm(Long teacherId, StudentInput input, Problems problems,
            Runnable checkEmail) {
        Teacher teacher = Teachers.lock(teachers, teacherId);
        problems.validate(validator, input);
        StudentChecks.Resolved resolved = checks.resolve(problems, teacherId, input);
        checkEmail.run();
        Student student = save(teacher, input, resolved);
        student.confirm(Instant.now(clock));
        return student;
    }

    private Student save(Teacher teacher, StudentInput input, StudentChecks.Resolved resolved) {
        Student student = new Student(teacher,
                new StudentContact(input.fullName(), input.email()), input.grade(),
                resolved.region(), Instant.now(clock));
        // A new student is a change of the answers too: timetables built before show them as
        // changed since (stage 5 decision 2). The caller locked the teacher's row.
        student.startOver(student.getContact(), student.getGrade(), teacher.answerChanged());
        fill(student, input, resolved);
        return students.save(student);
    }

    /**
     * Replaces a student's answer with another, checked by the same rules. The region stays: a
     * lesson of the active timetable may be at the student's home, and a new region without
     * travel times would stop the teacher from cancelling any lesson.
     *
     * <p>The caller has locked the teacher's row, and only then loaded the student. As in
     * {@link #registerFromForm}, the email is checked last. A confirmation the caller asked
     * for is recorded, even with the same answer.
     *
     * @param problems what the caller already found wrong, to be reported together
     * @param checkEmail checks the email, with the teacher's row locked; may throw
     */
    void change(Long teacherId, Student student, StudentInput input, Problems problems,
            Runnable checkEmail) {
        problems.validate(validator, input);
        if (input.regionId() != null && !input.regionId().equals(student.getRegionId())) {
            problems.add("regionId", ProblemCode.CANNOT_CHANGE);
        }
        StudentChecks.Resolved resolved = checks.resolve(problems, teacherId, input);
        checkEmail.run();
        if (!student.isConfirmed()) {
            student.confirm(Instant.now(clock));
        }
        replace(teacherId, student, input, resolved);
    }

    /**
     * Corrects a student's data on the teacher's side, by the rules of {@link #register}: an
     * email already another student's is reported with every other problem. Unlike the
     * student, the teacher may move them to another region. Records no confirmation: that is
     * the student's, or their parent's, to give.
     *
     * @throws ResourceNotFoundException if the student does not exist or is another teacher's
     */
    void edit(Long teacherId, Long studentId, StudentInput input) {
        Teachers.lock(teachers, teacherId);
        Student student = students.findByIdAndTeacherId(studentId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("student " + studentId));
        Problems problems = new Problems();
        problems.validate(validator, input);
        if (isTaken(input.email(), email -> students.existsByTeacherIdAndContactEmailAndIdNot(
                teacherId, email, studentId))) {
            problems.add("email", ProblemCode.DUPLICATE);
        }
        replace(teacherId, student, input, checks.resolve(problems, teacherId, input));
    }

    /** Asks only for an email that may be valid; a blank one is reported as required. */
    private static boolean isTaken(String email, Predicate<String> takenByAnother) {
        return email != null && !email.isBlank()
                && takenByAnother.test(Emails.normalize(email));
    }

    private void replace(Long teacherId, Student student, StudentInput input,
            StudentChecks.Resolved resolved) {
        if (StudentInputs.isStored(student, input)) {
            // The same answer again, such as a double tap, is no change to tell the teacher of.
            return;
        }
        student.startOver(new StudentContact(input.fullName(), input.email()), input.grade(),
                Teachers.require(teachers, teacherId).answerChanged());
        student.moveTo(resolved.region());
        students.flush();
        fill(student, input, resolved);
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
