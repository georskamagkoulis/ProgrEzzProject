package gr.skam.tutor.exception;

/**
 * What is wrong with one field of the data a teacher or student entered.
 *
 * <p>Codes, not sentences: the teacher app and the student form turn each code into a Greek
 * message, so the backend holds no user-facing text and the wording can change without a
 * deploy.
 */
public enum ProblemCode {

    /** A required value is missing or blank. */
    REQUIRED,
    /** A number is outside its allowed range. */
    OUT_OF_RANGE,
    /** A text or a list is longer than allowed. */
    TOO_LONG,
    /** Not a valid email address. */
    INVALID_EMAIL,
    /** Invalid for a reason none of the other codes describes. */
    INVALID,
    /** A time window ends at or before its start. */
    END_NOT_AFTER_START,
    /** A time or a duration is not on a 15-minute step. */
    NOT_ON_QUARTER_HOUR,
    /** Overlaps an earlier window of the same list. */
    OVERLAPPING,
    /** A spare (makeup) window overlaps the working hours. */
    MAKEUP_OVERLAPS_WORK,
    /** A spare (makeup) window overlaps hours taken by the tutoring school. */
    MAKEUP_OVERLAPS_BLOCKED,
    /** Repeats a value that must be unique, such as an email, a subject or a region pair. */
    DUPLICATE,
    /** Lesson durations must cover group sizes 1, 2, 3... without gaps. */
    NOT_CONSECUTIVE_FROM_ONE,
    /** This value cannot be changed here; the teacher must do it. */
    CANNOT_CHANGE,
    /** The region does not exist or is not one the teacher works in. */
    UNKNOWN_REGION,
    /** The subject does not exist or belongs to another teacher. */
    UNKNOWN_SUBJECT,
    /** A travel time from a region to itself. */
    SAME_REGION,
    /** A preferred window is not inside the hours the teacher offers. */
    OUTSIDE_OFFERED_HOURS,
    /** A window for lessons made up is not inside the teacher's spare hours. */
    OUTSIDE_SPARE_HOURS,
    /** A lesson that has already started cannot be cancelled, nor its change undone. */
    ALREADY_BEGUN,
    /** A lesson that no longer takes place this week cannot be cancelled again. */
    ALREADY_CANCELLED,
    /** The teacher's shortest lesson does not fit in the window, starting on :00 or :30. */
    SHORTER_THAN_LESSON
}
