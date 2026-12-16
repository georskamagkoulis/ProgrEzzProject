package gr.skam.tutor.service;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.entity.Subject;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.repository.SubjectRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks, loads and reads the names in one short, read-only transaction, before the solver.
 *
 * <p>{@code REPEATABLE_READ} makes every query of the transaction see the same snapshot: on
 * PostgreSQL the default, {@code READ COMMITTED}, takes a new snapshot per statement, so a
 * student registering in a new region between the readiness check and the loading could
 * otherwise break the checked data. A read-only transaction never fails to commit under this
 * isolation. The other services' methods called here join this transaction.
 */
@Component
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class ScheduleInputReader {

    private final ReadinessService readiness;
    private final ScheduleProblemLoader loader;
    private final StudentService students;
    private final SubjectRepository subjects;

    ScheduleInputReader(ReadinessService readiness, ScheduleProblemLoader loader,
            StudentService students, SubjectRepository subjects) {
        this.readiness = readiness;
        this.loader = loader;
        this.students = students;
        this.subjects = subjects;
    }

    /**
     * Reads a ready teacher's data.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the engine's input with the names of the same snapshot
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean, including for
     *         an unknown teacher
     */
    ScheduleInput read(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        if (!readiness.check(teacherId).isReady()) {
            throw new ScheduleNotReadyException(teacherId);
        }
        Map<Long, StudentSummary> studentsById = students.list(teacherId).stream()
                .collect(Collectors.toMap(StudentSummary::id, Function.identity()));
        Map<Long, String> subjectNamesById = subjects.findByTeacherIdOrderByNameAsc(teacherId)
                .stream()
                .collect(Collectors.toMap(Subject::getId, Subject::getName));
        return new ScheduleInput(loader.load(teacherId), studentsById, subjectNamesById);
    }
}
