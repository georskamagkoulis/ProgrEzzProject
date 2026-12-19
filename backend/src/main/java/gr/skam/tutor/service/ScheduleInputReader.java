package gr.skam.tutor.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import gr.skam.tutor.dto.LockedLessonView;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.repository.LockedLessonRepository;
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
     * The engine's input, the version of the teacher's adjustments in it, and its locks with
     * names.
     *
     * @param problem the engine's input, locked lessons and forbidden times included
     * @param adjustmentsVersion the teacher's adjustments version, read in the same snapshot
     * @param locks the same locks as the problem's, with names, to show the ones set aside
     */
    record Input(ScheduleProblem problem, int adjustmentsVersion, List<LockedLessonView> locks) {

        Input {
            locks = List.copyOf(locks);
        }
    }

    private final ReadinessService readiness;
    private final ScheduleProblemLoader loader;
    private final TeacherRepository teachers;
    private final LockedLessonRepository locks;
    private final TeacherNames names;

    ScheduleInputReader(ReadinessService readiness, ScheduleProblemLoader loader,
            TeacherRepository teachers, LockedLessonRepository locks, TeacherNames names) {
        this.readiness = readiness;
        this.loader = loader;
        this.teachers = teachers;
        this.locks = locks;
        this.names = names;
    }

    /**
     * Reads a ready teacher's data.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the engine's input, with the adjustments version and the locks it was read with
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
                Teachers.require(teachers, teacherId).getAdjustmentsVersion(),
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
