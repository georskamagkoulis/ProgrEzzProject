package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A teacher's whole week, replacing the previous one.
 *
 * <p>A missing list counts as empty.
 *
 * @param work hours the teacher wants to teach; may be empty while setting up
 * @param blocked hours taken by the tutoring school, subtracted from {@code work}
 * @param makeup spare hours for rescheduling cancelled lessons; must not overlap {@code work}
 * @param schoolRegionId the region of the tutoring school, so that the timetable leaves time
 *                       to get there; required when {@code blocked} is not empty, ignored
 *                       otherwise
 */
public record WeekInput(
        @Size(max = 50) List<@NotNull @Valid WindowInput> work,
        @Size(max = 50) List<@NotNull @Valid WindowInput> blocked,
        @Size(max = 50) List<@NotNull @Valid WindowInput> makeup,
        Long schoolRegionId) {

    /** Copies the lists; a missing list becomes empty, {@code null} elements are kept. */
    public WeekInput {
        work = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(work)));
        blocked = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(blocked)));
        makeup = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(makeup)));
    }

    /**
     * Creates the week of a teacher without a tutoring school.
     *
     * @param work see the record
     * @param blocked see the record; must be empty for the week to be valid
     * @param makeup see the record
     */
    public WeekInput(List<WindowInput> work, List<WindowInput> blocked,
            List<WindowInput> makeup) {
        this(work, blocked, makeup, null);
    }
}
