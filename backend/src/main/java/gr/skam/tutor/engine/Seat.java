package gr.skam.tutor.engine;

/**
 * A student's place in a lesson.
 *
 * @param learnerId the student
 * @param preferenceRank which of the student's preferences holds the lesson: 1 for the first
 *                       choice, 2 for the second, and so on; {@link #NOT_A_PREFERENCE} for a
 *                       lesson made up in the student's spare hours
 */
public record Seat(long learnerId, int preferenceRank) {

    /** The rank of a time the student can make only for a lesson made up. */
    public static final int NOT_A_PREFERENCE = 0;
}
