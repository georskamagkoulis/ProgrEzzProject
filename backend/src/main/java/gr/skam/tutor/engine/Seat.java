package gr.skam.tutor.engine;

/**
 * A student's place in a lesson.
 *
 * @param learnerId the student
 * @param preferenceRank which of the student's preferences holds the lesson: 1 for the first
 *                       choice, 2 for the second, and so on
 */
public record Seat(long learnerId, int preferenceRank) {
}
