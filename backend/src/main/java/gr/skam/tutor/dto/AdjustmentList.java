package gr.skam.tutor.dto;

import java.util.List;

/**
 * Everything the teacher locked or forbade, which holds in every build until removed.
 *
 * @param locks the locked lessons, in the order they were locked
 * @param forbidden the forbidden times, in the order they were forbidden
 */
public record AdjustmentList(List<LockedLessonView> locks, List<ForbiddenTimeView> forbidden) {

    /** Keeps unmodifiable copies of the lists. */
    public AdjustmentList {
        locks = List.copyOf(locks);
        forbidden = List.copyOf(forbidden);
    }
}
