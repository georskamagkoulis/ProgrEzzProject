package gr.skam.tutor.dto;

import java.util.List;
import java.util.Objects;

/**
 * A lock the build could not keep. It stays stored, and is tried again in every build until
 * the teacher unlocks it; if the data changes back, it holds again.
 *
 * @param lock the lock, as {@link AdjustmentList} shows it
 * @param reason why it was set aside
 * @param conflictsWithLockIds the newer kept lock it conflicts with, so at most one today;
 *                             empty when the reason is the data, the tutoring school or several
 *                             locks together. A list, so that a reason with several locks to
 *                             name can do so later without changing the app's contract
 */
public record SetAsideLock(LockedLessonView lock, SetAsideReason reason,
        List<Long> conflictsWithLockIds) {

    /**
     * Checks the parts and keeps an unmodifiable copy of the ids.
     *
     * @throws NullPointerException if a part or an id is {@code null}
     */
    public SetAsideLock {
        Objects.requireNonNull(lock, "lock");
        Objects.requireNonNull(reason, "reason");
        conflictsWithLockIds = List.copyOf(conflictsWithLockIds);
    }
}
