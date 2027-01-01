package gr.skam.tutor.dto;

/**
 * What an alternative timetable pays compared with the best one, weight by weight. An
 * alternative never places fewer lessons, so placement is not here.
 *
 * <p>Zero means "as good as the best", and a negative value is a gain. The weights are
 * strictly ordered, so at the first weight where the two differ the alternative is worse
 * (unless the best was not proven best); below it, anything goes: an alternative may pay
 * preference steps to save travel minutes, for example, which shows as a positive
 * {@code preferenceSteps} and a negative {@code travelMinutes}.
 *
 * @param lessonsAlone how many more lessons are alone for students who asked for a group
 * @param brokenWishes how many more times it breaks a wish of the teacher; 0 without wishes
 * @param preferenceSteps how many more steps below the students' first choices, a step of the
 *                        last year of upper high school counting three
 * @param travelMinutes how many more minutes the teacher travels in the week
 */
public record Trade(int lessonsAlone, int brokenWishes, int preferenceSteps,
        int travelMinutes) {
}
