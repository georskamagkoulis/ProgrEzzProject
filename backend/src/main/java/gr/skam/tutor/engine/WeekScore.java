package gr.skam.tutor.engine;

/**
 * The cost of a rearranged week under each weight, in the order they are minimized.
 *
 * @param missingMakeUps the lessons to be made up that found no time
 * @param idleMinutes the minutes the teacher waits between two stops in a row of a day,
 *                    after the trip between them; not the time before the first stop of a
 *                    day or after the last
 * @param studentsMoved the students of lessons that were not cancelled and moved
 * @param travelMinutes the minutes the teacher travels between stops in the week
 */
public record WeekScore(long missingMakeUps, long idleMinutes, long studentsMoved,
        long travelMinutes) {
}
