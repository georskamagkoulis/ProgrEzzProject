package gr.skam.tutor.dto;

import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.ProblemCode;

/**
 * A stored preference that no longer fits the teacher's setup, for example after the teacher
 * changed their week or their lesson lengths. The teacher should ask the student again.
 *
 * @param studentId the student's id
 * @param fullName the student's name
 * @param priority the rank of the preference, 1 being the first choice
 * @param window the preferred window
 * @param reason {@code OUTSIDE_OFFERED_HOURS} or {@code SHORTER_THAN_LESSON}
 */
public record PreferenceIssue(Long studentId, String fullName, int priority,
        WeeklyInterval window, ProblemCode reason) {
}
