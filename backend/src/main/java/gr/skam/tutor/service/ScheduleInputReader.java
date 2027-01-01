package gr.skam.tutor.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import gr.skam.tutor.dto.LockedLessonView;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.entity.BuildStamp;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.repository.LockedLessonRepository;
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
     * The engine's input, when it was read, and its locks with names.
     *
     * @param problem the engine's input, locked lessons, forbidden times and wishes included
     * @param stamp when it was read, and the teacher's adjustments version in the same snapshot
     * @param locks the same locks as the problem's, with names, to show the ones set aside
     */
    record Input(ScheduleProblem problem, BuildStamp stamp, List<LockedLessonView> locks) {

        Input {
            locks = List.copyOf(locks);
        }

        int adjustmentsVersion() {
            return stamp.adjustmentsVersion();
        }
    }

    private final ReadinessService readiness;
    private final ScheduleProblemLoader loader;
    private final BuildStamps stamps;
    private final LockedLessonRepository locks;
    private final TeacherNames names;

    ScheduleInputReader(ReadinessService readiness, ScheduleProblemLoader loader,
            BuildStamps stamps, LockedLessonRepository locks, TeacherNames names) {
        this.readiness = readiness;
        this.loader = loader;
        this.stamps = stamps;
        this.locks = locks;
        this.names = names;
    }

    /**
     * Reads a ready teacher's data.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the engine's input, with its stamp and the locks it was read with
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean, including for
     *         an unknown teacher
     */
    Input read(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        BuildStamp stamp = stamps.now(teacherId);
        if (!readiness.check(teacherId).isReady()) {
            throw new ScheduleNotReadyException(teacherId);
        }
        return new Input(loader.load(teacherId), stamp,
                AdjustmentViews.locks(names.of(teacherId),
                        locks.findByTeacherIdOrderById(teacherId)));
    }

    /**
     * Reads a teacher's data with only some of the students, as if there were no others; for a
     * rearranged week, not for a build.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param studentIds the students to include; must not be {@code null}
     * @return the engine's input
     * @throws NullPointerException if an argument is {@code null}
     * @throws ScheduleNotReadyException if data a week needs is missing for these students;
     *         preferences that no longer fit are not an obstacle
     */
    ScheduleProblem readFor(Long teacherId, Set<Long> studentIds) {
        if (!readiness.check(teacherId, studentIds).isReadyForAWeek()) {
            throw new ScheduleNotReadyException(teacherId);
        }
        return loader.load(teacherId, studentIds);
    }
}
