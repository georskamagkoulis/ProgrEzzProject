package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * What the teacher saw in {@link HoursNews} when they pressed "send": an email cannot be taken
 * back, so it goes only to the students the teacher saw, about the timetable they saw.
 *
 * @param timetableId the timetable in use
 * @param needsRebuild whether the teacher saw that lessons are missing from it; required, since
 *                     a missing value makes the body unreadable (400 {@code BAD_REQUEST})
 * @param studentIds the students who will get an email, in any order; a missing list becomes
 *                   empty, and matches only when there is nobody to email
 */
public record SeenHoursNews(@NotNull Long timetableId, boolean needsRebuild,
        List<@NotNull Long> studentIds) {

    /** Copies the list; {@code null} elements are kept, to be reported as REQUIRED. */
    public SeenHoursNews {
        studentIds = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(studentIds)));
    }
}
