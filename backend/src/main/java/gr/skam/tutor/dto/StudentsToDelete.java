package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * The students a teacher chose to delete together.
 *
 * @param studentIds their ids, at least 1 and up to 100, as many as a teacher may have
 */
public record StudentsToDelete(@NotEmpty @Size(max = 100) List<@NotNull Long> studentIds) {

    /** Copies the list; {@code null} elements are kept, to be reported as REQUIRED. */
    public StudentsToDelete {
        studentIds = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(studentIds)));
    }
}
