package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import gr.skam.tutor.entity.Grade;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A new student with their subjects and ranked time preferences.
 *
 * <p>The rank of each preference is its position in the list: the first is the first
 * choice. This makes gaps or repeated ranks impossible instead of something to check.
 *
 * @param fullName the name the teacher knows the student by, up to 100 characters
 * @param email where the lesson time is sent; stored trimmed and in lower case
 * @param grade the school grade
 * @param regionId where the student lives, as a region only (GDPR)
 * @param enrollments the subjects taken, 1 to 5, each subject once
 * @param preferences 1 to 10 windows inside the teacher's offered hours, best first
 */
public record StudentInput(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull Grade grade,
        @NotNull Long regionId,
        @NotEmpty @Size(max = 5) List<@NotNull @Valid EnrollmentInput> enrollments,
        @NotEmpty @Size(max = 10) List<@NotNull @Valid WindowInput> preferences) {

    /** Copies the lists (missing becomes empty, {@code null} elements kept); trims the texts. */
    public StudentInput {
        fullName = Inputs.strip(fullName);
        email = Inputs.strip(email);
        enrollments = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(enrollments)));
        preferences = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(preferences)));
    }
}
