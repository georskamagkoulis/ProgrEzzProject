package gr.skam.tutor.entity;

/** Whether a student wants a lesson alone or with others (the first weight). */
public enum GroupPreference {

    /** Only one-to-one lessons. */
    ALONE,

    /** Prefers a group lesson, with students of the same grade and subject. */
    GROUP,

    /** Either is fine. */
    EITHER
}
