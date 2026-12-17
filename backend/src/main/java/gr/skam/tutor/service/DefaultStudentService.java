package gr.skam.tutor.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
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
    public List<StudentSummary> list(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return students.findByTeacherIdOrderByContactFullNameAsc(teacherId).stream()
                .map(student -> new StudentSummary(student.getId(), student.getFullName(),
                        student.getGrade(), student.getRegionName()))
                .sorted(Comparator.comparing(StudentSummary::fullName, GreekOrder.names()))
                .toList();
    }
}
