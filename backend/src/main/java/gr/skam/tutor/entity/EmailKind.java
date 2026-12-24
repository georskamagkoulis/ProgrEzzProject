package gr.skam.tutor.entity;

/** What kind of thing an email to a student is about; see {@link EmailTopic}. */
public enum EmailKind {
    /** Carries the student's personal link, to confirm the address and to change the answer. */
    PERSONAL_LINK,
    /** Tells the student's lessons of every week, or that there are none any more. */
    WEEKLY_HOURS,
    /** Tells how one week differs from the others, or that it does not any more. */
    WEEK_CHANGES
}
