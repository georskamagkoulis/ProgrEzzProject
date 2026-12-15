package gr.skam.tutor.entity;

/** What a teacher's weekly time window means for scheduling. */
public enum WindowKind {

    /** Hours the teacher wants to teach private lessons. */
    WORK,

    /** Optional spare hours, used only to reschedule cancelled lessons. */
    MAKEUP,

    /** Hours taken by the tutoring school (frontistirio); subtracted from {@link #WORK}. */
    BLOCKED
}
