package gr.skam.tutor.dto;

/** Why a locked lesson was set aside in a build; the app shows each in Greek. */
public enum SetAsideReason {
    /**
     * It is no longer a possible lesson with today's data: a student left, moved, dropped the
     * subject, asked to be alone or no longer prefers the time; the teacher no longer offers
     * the time; or the lesson length changed.
     */
    NO_LONGER_FITS,
    /** The teacher also forbade its time to one of its students. */
    FORBIDDEN,
    /** No time for the trip between it and the tutoring school. */
    NO_TIME_TO_TRAVEL_TO_SCHOOL,
    /** It overlaps a newer lock. */
    OVERLAP,
    /** A student of it has a newer lock of the same subject on the same day. */
    SAME_SUBJECT_SAME_DAY,
    /** With the newer locks, a student of it would have more lessons than they take a week. */
    MORE_THAN_LESSONS_PER_WEEK,
    /** No time for the trip between it and a newer lock. */
    NO_TIME_TO_TRAVEL
}
