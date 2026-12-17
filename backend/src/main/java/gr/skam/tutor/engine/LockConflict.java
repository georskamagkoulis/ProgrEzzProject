package gr.skam.tutor.engine;

import java.util.Objects;
import java.util.Optional;

/**
 * Why a locked lesson was set aside: it cannot be kept as it is.
 *
 * @param kind what is wrong
 * @param lock the lock set aside
 * @param other the newer lock it conflicts with, which was kept; empty when the conflict is
 *              with the data, the tutoring school, or several kept locks together
 */
public record LockConflict(Kind kind, LessonLock lock, Optional<LessonLock> other) {

    /** What is wrong with a locked lesson. */
    public enum Kind {
        /**
         * It is no longer a possible lesson with the data as it is now: a student left, moved
         * or no longer takes the subject (or that class), asked to be alone, or no longer
         * prefers the time; the teacher no longer offers the time; the lesson length for that
         * many students changed; or it does not start at :00 or :30.
         */
        NO_LONGER_FITS,
        /**
         * The teacher also forbade a time overlapping it, for its subject, to one of its
         * students.
         */
        FORBIDDEN,
        /** No time for the trip between it and the tutoring school. */
        NO_TIME_TO_TRAVEL_TO_SCHOOL,
        /** It overlaps {@code other}. */
        OVERLAP,
        /** A student of it has {@code other}, of the same subject, on the same day. */
        SAME_SUBJECT_SAME_DAY,
        /**
         * With it, a student of it would have more locked lessons of the subject than lessons
         * a week.
         */
        MORE_THAN_LESSONS_PER_WEEK,
        /** No time for the teacher's trip between it and {@code other}. */
        NO_TIME_TO_TRAVEL
    }

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public LockConflict {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(lock, "lock");
        Objects.requireNonNull(other, "other");
    }
}
