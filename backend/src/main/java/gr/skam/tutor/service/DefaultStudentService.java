package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.StudentContact;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TeacherRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultStudentService implements StudentService {

    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final StudentChecks checks;
    private final Validator validator;
    private final Clock clock;

    DefaultStudentService(TeacherRepository teachers, StudentRepository students,
            StudentChecks checks, Validator validator, Clock clock) {
        this.teachers = teachers;
        this.students = students;
        this.checks = checks;
        this.validator = validator;
        this.clock = clock;
    }

    @Override
    public Long register(Long teacherId, StudentInput input) {
        Teacher teacher = Teachers.require(teachers, teacherId);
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
        return students.save(student).getId();
    }

    @Override
    public void delete(Long teacherId, Long studentId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentId, "studentId");
        Student student = students.findByIdAndTeacherId(studentId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("student " + studentId));
        students.delete(student);
    }

    // Regions are read in batches (hibernate.default_batch_fetch_size), not one per student.
    @Override
    @Transactional(readOnly = true)
    public List<StudentSummary> list(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return students.findByTeacherIdOrderByContactFullNameAsc(teacherId).stream()
                .map(student -> new StudentSummary(student.getId(), student.getFullName(),
                        student.getGrade(), student.getRegionName()))
                .sorted(Comparator.comparing(StudentSummary::fullName, GreekOrder.names()))
                .toList();
    }
}
