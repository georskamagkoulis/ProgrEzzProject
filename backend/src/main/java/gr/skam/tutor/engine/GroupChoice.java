package gr.skam.tutor.engine;

/**
 * Whether a student wants a subject's lessons alone or with others (the first weight).
 *
 * <p>The engine's own copy of the stored preference, so the engine does not depend on the
 * persistence classes.
 */
public enum GroupChoice {

    /** Only one-to-one lessons; never placed in a group. */
    ALONE,

    /** Prefers a group; a lesson alone is allowed but costs under the first weight. */
    GROUP,

    /** Either is fine; no cost either way. */
    EITHER
}
