package gr.skam.tutor.service;

import java.util.Objects;

import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks and loads a teacher's data in one short, read-only transaction, before the solver.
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

    /**
     * The engine's input and the version of the teacher's adjustments in it.
     *
     * @param problem the engine's input, locked lessons and forbidden times included
     * @param adjustmentsVersion the teacher's adjustments version, read in the same snapshot
     */
    record Input(ScheduleProblem problem, int adjustmentsVersion) {
    }

    private final ReadinessService readiness;
    private final ScheduleProblemLoader loader;
    private final TeacherRepository teachers;

    ScheduleInputReader(ReadinessService readiness, ScheduleProblemLoader loader,
            TeacherRepository teachers) {
        this.readiness = readiness;
        this.loader = loader;
        this.teachers = teachers;
    }

    /**
     * Reads a ready teacher's data.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the engine's input, with the adjustments version it was read with
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean, including for
     *         an unknown teacher
     */
    Input read(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        if (!readiness.check(teacherId).isReady()) {
            throw new ScheduleNotReadyException(teacherId);
        }
        return new Input(loader.load(teacherId),
                Teachers.require(teachers, teacherId).getAdjustmentsVersion());
    }
}
