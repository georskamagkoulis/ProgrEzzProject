package gr.skam.tutor.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.StudentContact;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.StudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultStudentService implements StudentService {

    private final StudentRegistration registration;
    private final StudentErasure erasure;
    private final StudentRepository students;

    DefaultStudentService(StudentRegistration registration, StudentErasure erasure,
            StudentRepository students) {
        this.registration = registration;
        this.erasure = erasure;
        this.students = students;
    }

    @Override
    public Long register(Long teacherId, StudentInput input) {
        return registration.register(teacherId, input);
    }

    @Override
    public void delete(Long teacherId, Long studentId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentId, "studentId");
        erasure.erase(teacherId, studentId);
    }

    @Override
    @Transactional(readOnly = true)
    public StudentInput details(Long teacherId, Long studentId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentId, "studentId");
        return students.findByIdAndTeacherId(studentId, teacherId)
                .map(DefaultStudentService::asSubmitted)
                .orElseThrow(() -> new ResourceNotFoundException("student " + studentId));
    }

    private static StudentInput asSubmitted(Student student) {
        StudentContact contact = student.getContact();
        return new StudentInput(contact.fullName(), contact.email(), student.getGrade(),
                student.getRegionId(),
                student.getEnrollments().stream()
                        .map(taken -> new EnrollmentInput(taken.getSubjectId(),
                                taken.getLessonsPerWeek(), taken.getGroupPreference()))
                        .toList(),
                student.getPreferences().stream()
                        .map(preference -> WindowInput.of(preference.getInterval()))
                        .toList(),
                student.getMakeupWindows().stream().map(WindowInput::of).toList());
    }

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
