package gr.skam.tutor.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.LockedLessonView;
import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.SetAsideReason;
import gr.skam.tutor.engine.LessonLock;
import gr.skam.tutor.engine.LockConflict;

/** Puts names on the locks the engine set aside. */
final class SetAsideLocks {

    private SetAsideLocks() {
        // Static helper only.
    }

    /**
     * The set-aside locks, ready to show.
     *
     * @param conflicts the engine's set-aside locks, in week order
     * @param locks every lock of the problem, with names, read in the same snapshot
     * @return one per conflict, in the same order
     * @throws IllegalStateException if a set-aside lock is not among {@code locks}: they come
     *         from the same snapshot, so that is a bug
     */
    static List<SetAsideLock> of(List<LockConflict> conflicts, List<LockedLessonView> locks) {
        Map<Long, LockedLessonView> locksById = locks.stream()
                .collect(Collectors.toMap(LockedLessonView::id, Function.identity()));
        return conflicts.stream()
                .map(conflict -> new SetAsideLock(view(locksById, conflict.lock().id()),
                        reason(conflict.kind()),
                        conflict.other().map(LessonLock::id).stream().toList()))
                .toList();
    }

    private static LockedLessonView view(Map<Long, LockedLessonView> locksById, long id) {
        return Optional.ofNullable(locksById.get(id))
                .orElseThrow(() -> new IllegalStateException("No lock " + id));
    }

    // A switch, not valueOf: the app's codes are a contract of their own, and the compiler
    // checks that every kind of the engine has one.
    private static SetAsideReason reason(LockConflict.Kind kind) {
        return switch (kind) {
            case NO_LONGER_FITS -> SetAsideReason.NO_LONGER_FITS;
            case FORBIDDEN -> SetAsideReason.FORBIDDEN;
            case NO_TIME_TO_TRAVEL_TO_SCHOOL -> SetAsideReason.NO_TIME_TO_TRAVEL_TO_SCHOOL;
            case OVERLAP -> SetAsideReason.OVERLAP;
            case SAME_SUBJECT_SAME_DAY -> SetAsideReason.SAME_SUBJECT_SAME_DAY;
            case MORE_THAN_LESSONS_PER_WEEK -> SetAsideReason.MORE_THAN_LESSONS_PER_WEEK;
            case NO_TIME_TO_TRAVEL -> SetAsideReason.NO_TIME_TO_TRAVEL;
        };
    }
}
