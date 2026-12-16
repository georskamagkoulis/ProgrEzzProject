package gr.skam.tutor.engine;

import java.util.List;

/**
 * Thrown before the solver starts when the locked lessons cannot all be kept; nothing is
 * built. The teacher unlocks some of them, or fixes the data, and asks again.
 */
public class LockedLessonsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Every conflict found, in week order of the locked lessons. */
    // Transient: a conflict holds an Optional, which is not serializable. The exception is
    // never serialized (it ends as an HTTP answer in the same process), so nothing is lost.
    private final transient List<LockConflict> conflicts;

    /**
     * Creates the exception.
     *
     * @param conflicts every conflict found; not empty
     * @throws IllegalArgumentException if {@code conflicts} is empty
     * @throws NullPointerException if {@code conflicts} or one of them is {@code null}
     */
    public LockedLessonsException(List<LockConflict> conflicts) {
        super(message(conflicts));
        this.conflicts = List.copyOf(conflicts);
    }

    // A static helper, because in Java 21 nothing may run before super(...).
    private static String message(List<LockConflict> conflicts) {
        if (conflicts.isEmpty()) {
            throw new IllegalArgumentException("At least one conflict is required");
        }
        return conflicts.size() + " locked lesson conflict(s), the first "
                + conflicts.getFirst().kind();
    }

    /**
     * Every conflict found.
     *
     * @return the conflicts, in week order of the locked lessons; never empty
     */
    public List<LockConflict> getConflicts() {
        return conflicts;
    }
}
