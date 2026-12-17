package gr.skam.tutor.engine;

import java.util.Objects;
import java.util.Optional;

/**
 * Why a locked lesson cannot be kept as it is.
 *
 * @param kind what is wrong
 * @param lesson the locked lesson
 * @param other the other locked lesson it conflicts with; empty when the conflict is with the
 *              data or the tutoring school
 */
public record LockConflict(Kind kind, PlacedLesson lesson, Optional<PlacedLesson> other) {

    /** What is wrong with a locked lesson. */
    public enum Kind {
        /**
         * It is no longer a possible lesson with the data as it is now: a student left, moved
         * or no longer takes the subject (or that class), asked to be alone, or no longer
         * prefers the time; the teacher no longer offers the time; the lesson length for that
         * many students changed; or it does not start at :00 or :30.
         */
        NO_LONGER_FITS,
        /** It overlaps {@code other}. */
        OVERLAP,
        /** No time for the teacher's trip between it and {@code other}. */
        NO_TIME_TO_TRAVEL,
        /** No time for the trip between it and the tutoring school. */
        NO_TIME_TO_TRAVEL_TO_SCHOOL,
        /** A student of it has {@code other}, of the same subject, on the same day. */
        SAME_SUBJECT_SAME_DAY,
        /** A student of it has more locked lessons of the subject than lessons a week. */
        MORE_THAN_LESSONS_PER_WEEK,
        /**
         * The teacher also forbade a time overlapping it, for its subject, to one of its
         * students.
         */
        FORBIDDEN
    }

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public LockConflict {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(lesson, "lesson");
        Objects.requireNonNull(other, "other");
    }
}
