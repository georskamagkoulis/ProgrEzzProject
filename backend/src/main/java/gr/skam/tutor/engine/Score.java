package gr.skam.tutor.engine;

/**
 * What the timetable costs under each weight; lower is better, 0 is perfect.
 *
 * <p>The weights are strictly ordered: a timetable with a lower placement cost is better
 * whatever its other costs, and so on down the list; only the teacher's wishes, listed last,
 * come before the preferred times.
 *
 * @param placementCost missing lessons, each counted three times for a student in the last
 *                      year of upper high school
 * @param groupingCost lessons alone of students who asked for a group (the first weight)
 * @param preferenceCost for every seat, how far below the first choice it is (0 for the
 *                       first choice, 1 for the second...), counted three times for the last
 *                       year of upper high school (the second and third weights)
 * @param travelMinutes the minutes the teacher travels between lessons in the week, not
 *                      counting trips from and to home (the fourth weight)
 * @param brokenWishes how many times a wish of the teacher is broken ({@link TeacherWish});
 *                     comes after {@code groupingCost} and before {@code preferenceCost}
 */
public record Score(long placementCost, long groupingCost, long preferenceCost,
        long travelMinutes, long brokenWishes) {

    /**
     * The score of a timetable that breaks no wish, such as of a teacher without any.
     *
     * @param placementCost see the record
     * @param groupingCost see the record
     * @param preferenceCost see the record
     * @param travelMinutes see the record
     */
    public Score(long placementCost, long groupingCost, long preferenceCost,
            long travelMinutes) {
        this(placementCost, groupingCost, preferenceCost, travelMinutes, 0);
    }
}
