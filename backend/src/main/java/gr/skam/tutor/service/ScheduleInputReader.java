package gr.skam.tutor.service;

import java.util.Objects;

import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.exception.ScheduleNotReadyException;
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

    private final ReadinessService readiness;
    private final ScheduleProblemLoader loader;

    ScheduleInputReader(ReadinessService readiness, ScheduleProblemLoader loader) {
        this.readiness = readiness;
        this.loader = loader;
    }

    /**
     * Reads a ready teacher's data.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the engine's input
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean, including for
     *         an unknown teacher
     */
    ScheduleProblem read(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        if (!readiness.check(teacherId).isReady()) {
            throw new ScheduleNotReadyException(teacherId);
        }
        return loader.load(teacherId);
    }
}
