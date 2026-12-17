package gr.skam.tutor.engine;

import java.util.List;

/**
 * The teacher's own changes to a timetable, which hold whenever it is built again.
 *
 * @param locked lessons that take place exactly as locked, at the same host's home, oldest
 *               first; a lock that cannot be kept, with the data as it is now or together with
 *               a newer lock, is set aside (see {@link Schedule#setAsideLocks()})
 * @param forbidden times when a student may have no lesson of a subject; one of a student or
 *                  a subject no longer in the problem is ignored, as it forbids nothing
 */
public record Adjustments(List<LessonLock> locked, List<ForbiddenTime> forbidden) {

    /** No locked lessons and no forbidden times. */
    public static final Adjustments NONE = new Adjustments(List.of(), List.of());

    /**
     * Keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a list or one of its elements is {@code null}
     */
    public Adjustments {
        locked = List.copyOf(locked);
        forbidden = List.copyOf(forbidden);
    }
}
