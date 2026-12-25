package gr.skam.tutor.service;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.ActiveTimetableRepository;
import gr.skam.tutor.repository.StudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultStudentService implements StudentService {

    private static final String TEACHER_ID = "teacherId";
    private static final String STUDENT_ID = "studentId";

    private final StudentRegistration registration;
    private final StudentErasure erasure;
    private final StudentRepository students;
    private final ActiveTimetableRepository activeTimetables;
    private final Outbox outbox;

    DefaultStudentService(StudentRegistration registration, StudentErasure erasure,
            StudentRepository students, ActiveTimetableRepository activeTimetables,
            Outbox outbox) {
        this.registration = registration;
        this.erasure = erasure;
        this.students = students;
        this.activeTimetables = activeTimetables;
        this.outbox = outbox;
    }

    @Override
    public Long register(Long teacherId, StudentInput input) {
        return registration.register(teacherId, input, new Problems()).getId();
    }

    @Override
    public void update(Long teacherId, Long studentId, StudentInput input) {
        Objects.requireNonNull(teacherId, TEACHER_ID);
        Objects.requireNonNull(studentId, STUDENT_ID);
        Objects.requireNonNull(input, "input");
        outbox.keepOnlyThoseTo(registration.edit(teacherId, studentId, input));
    }

    @Override
    public void delete(Long teacherId, Long studentId) {
        Objects.requireNonNull(teacherId, TEACHER_ID);
        Objects.requireNonNull(studentId, STUDENT_ID);
        erasure.erase(teacherId, studentId);
    }

    @Override
    public void deleteAll(Long teacherId, Collection<Long> studentIds) {
        Objects.requireNonNull(teacherId, TEACHER_ID);
        Objects.requireNonNull(studentIds, "studentIds");
        erasure.eraseAll(teacherId, studentIds);
    }

    @Override
    @Transactional(readOnly = true)
    public StudentInput details(Long teacherId, Long studentId) {
        Objects.requireNonNull(teacherId, TEACHER_ID);
        Objects.requireNonNull(studentId, STUDENT_ID);
        return students.findByIdAndTeacherId(studentId, teacherId)
                .map(StudentInputs::of)
                .orElseThrow(() -> new ResourceNotFoundException("student " + studentId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentSummary> list(Long teacherId) {
        Objects.requireNonNull(teacherId, TEACHER_ID);
        Optional<Integer> known = activeTimetables.findAnswersVersion(teacherId);
        Set<Long> inTimetable = activeTimetables.findStudentIds(teacherId);
        return students.findByTeacherIdOrderByContactFullNameAsc(teacherId).stream()
                .map(student -> new StudentSummary(student.getId(), student.getFullName(),
                        student.getGrade(), student.getRegionName(),
                        known.filter(student::changedAfter).isPresent(),
                        student.isEmailConfirmed(), student.getCreatedAt(),
                        student.isFromForm(), inTimetable.contains(student.getId())))
                .sorted(Comparator.comparing(StudentSummary::fullName, GreekOrder.names()))
                .toList();
    }
}
