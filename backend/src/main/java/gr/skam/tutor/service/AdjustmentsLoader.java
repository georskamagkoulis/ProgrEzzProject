package gr.skam.tutor.service;

import java.util.List;
import java.util.Objects;

import gr.skam.tutor.engine.Adjustments;
import gr.skam.tutor.engine.ForbiddenTime;
import gr.skam.tutor.engine.LessonLock;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.engine.TeacherWish;
import gr.skam.tutor.entity.ForbiddenWindow;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.LockedLesson;
import gr.skam.tutor.repository.ForbiddenWindowRepository;
import gr.skam.tutor.repository.LockedLessonRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads a teacher's locked lessons, forbidden times and wishes in the engine's form.
 *
 * <p>Read in the transaction of {@link ScheduleInputReader}, in the same snapshot as the rest
 * of the engine's input. Locks and forbidden times come in the order they were made, so the
 * same stored adjustments always give the engine the same input.
 */
@Component
@Transactional(readOnly = true)
class AdjustmentsLoader {

    // A lock is matched by subject, time, home and students, never by rank (SameLesson): the
    // rank of each seat is the engine's to work out from today's preferences.
    private static final int RANK_NOT_COMPARED = 1;

    private final LockedLessonRepository locks;
    private final ForbiddenWindowRepository forbidden;
    private final SavedWishes savedWishes;

    AdjustmentsLoader(LockedLessonRepository locks, ForbiddenWindowRepository forbidden,
            SavedWishes savedWishes) {
        this.locks = locks;
        this.forbidden = forbidden;
        this.savedWishes = savedWishes;
    }

    /**
     * What the teacher would like of every timetable.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the wishes about regions, then those about days; empty for a teacher with none
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    List<TeacherWish> wishes(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return savedWishes.forEngine(teacherId);
    }

    /**
     * The teacher's adjustments.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the locks and forbidden times; equal to {@link Adjustments#NONE} for a teacher
     *         with none, or an unknown teacher
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    Adjustments load(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        // Ids grow with every new lock, so their order is the order the locks were made: the
        // engine keeps the newest when two conflict.
        List<LessonLock> locked = locks.findByTeacherIdOrderById(teacherId).stream()
                .map(lock -> new LessonLock(lock.getId(), lesson(lock)))
                .toList();
        List<ForbiddenTime> times = forbidden.findByTeacherIdOrderById(teacherId).stream()
                .map(AdjustmentsLoader::time)
                .toList();
        return new Adjustments(locked, times);
    }

    private static PlacedLesson lesson(LockedLesson lock) {
        LessonHome home = lock.getHome();
        List<Seat> seats = lock.getStudentIds().stream()
                .map(id -> new Seat(id, RANK_NOT_COMPARED))
                .toList();
        return new PlacedLesson(lock.getSubjectId(),
                ScheduleProblemLoader.window(lock.getInterval()), home.hostStudentId(),
                home.regionId(), seats);
    }

    private static ForbiddenTime time(ForbiddenWindow window) {
        return new ForbiddenTime(window.getStudentId(), window.getSubjectId(),
                ScheduleProblemLoader.window(window.getInterval()));
    }
}
