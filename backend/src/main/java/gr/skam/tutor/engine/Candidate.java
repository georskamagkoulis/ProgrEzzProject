package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * A lesson that could take place: one subject, one time, one group size, at a home in one
 * region. The solver decides which candidates happen and who joins each.
 *
 * <p>Only students in {@code fittingLearnerIds} may join: they take the subject, are in the
 * cohort, accept a group if {@code groupSize > 1}, and have a preference that contains the
 * whole lesson. There are always at least {@code groupSize} of them, and at least one lives
 * in {@code regionId}.
 *
 * <p>The lesson takes place at a member's home, so the host must be one of the students who
 * actually join:
 * <ul>
 *   <li>For one student this is settled here: only students of {@code regionId} are listed.
 *       </li>
 *   <li>For a group, every fitting student is listed, because the others travel to the host.
 *       The solver's model must then require that at least one member lives in
 *       {@code regionId}; the list alone does not guarantee it.</li>
 * </ul>
 *
 * @param subjectId the subject taught
 * @param cohort the grade of every student who may join
 * @param startSlot the first slot of the lesson, counted from Monday 00:00
 * @param endSlot the slot just after the lesson
 * @param groupSize how many students the lesson is for; it sets the length
 * @param regionId the region of the host student's home, where the lesson takes place
 * @param fittingLearnerIds the students who may join, in ascending order
 */
record Candidate(long subjectId, String cohort, int startSlot, int endSlot, int groupSize,
        long regionId, List<Long> fittingLearnerIds) {

    Candidate {
        fittingLearnerIds = List.copyOf(fittingLearnerIds);
    }

    DayOfWeek day() {
        return WeekWindow.dayOf(startSlot);
    }

    LocalTime start() {
        return WeekWindow.timeOf(startSlot);
    }

    LocalTime end() {
        return WeekWindow.timeOf(endSlot);
    }

    /**
     * Which of a fitting student's preferences holds the whole lesson: 1 for the first choice.
     *
     * @throws java.util.NoSuchElementException if the student is not one of the fitting ones
     */
    int rankFor(Learner learner) {
        return learner.rankOf(startSlot, endSlot).orElseThrow();
    }
}
