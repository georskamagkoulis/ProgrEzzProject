package gr.skam.tutor.dto;

import gr.skam.tutor.entity.GroupPreference;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * A subject a student takes.
 *
 * @param subjectId one of the teacher's subjects
 * @param lessonsPerWeek 1 to 5
 * @param groupPreference alone, in a group, or either
 */
public record EnrollmentInput(@NotNull Long subjectId,
        @NotNull @Min(1) @Max(5) Integer lessonsPerWeek,
        @NotNull GroupPreference groupPreference) {
}
