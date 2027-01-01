package gr.skam.tutor.dto;

/**
 * Why a saved timetable no longer matches today's data (stage 5 decision 2). The timetable
 * still holds; building again would take the change into account.
 */
public enum ChangeReason {

    /**
     * A student registered after the timetable was built, or saved a different answer since,
     * even a corrected name; the student list shows the same.
     */
    STUDENTS_CHANGED,

    /** A lesson's length is not the teacher's length today for a group of its size. */
    DURATION_CHANGED,

    /** A lesson is no longer inside the teacher's working hours. */
    OUTSIDE_WORK_HOURS,

    /**
     * The tutoring school's hours now overlap a lesson. A school that only touches a lesson,
     * with no time left for the trip between them, is not shown.
     */
    SCHOOL_OVER_LESSON,

    /**
     * A student's makeup hours are no longer inside the teacher's makeup hours, so they no
     * longer count when a lesson is cancelled.
     */
    MAKEUP_HOURS_CHANGED,

    /**
     * The teacher's wishes changed after the timetable was built, even if a later change took
     * the first back. It is about no lesson in particular: {@link Timetable#wishesNotKept} is
     * by today's wishes, which the timetable did not know.
     */
    WISHES_CHANGED
}
