package gr.skam.tutor.entity;

/** What an email to a student is about. A newer one replaces those of its kind still waiting. */
public enum EmailKind {
    /** Carries the student's personal link, to confirm the address and to change the answer. */
    PERSONAL_LINK,
    /** Tells the student's lessons of every week, or that there are none any more. */
    WEEKLY_HOURS
}
