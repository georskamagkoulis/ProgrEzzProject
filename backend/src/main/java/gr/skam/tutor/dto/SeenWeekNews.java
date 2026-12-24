package gr.skam.tutor.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * What the teacher saw in {@link WeekNews} when they pressed "send".
 *
 * @param weekStart the Monday of the week to tell of
 * @param studentIds the students who will get an email, in any order; a missing list becomes
 *                   empty, and matches only when there is nobody to email
 */
public record SeenWeekNews(@NotNull LocalDate weekStart, List<@NotNull Long> studentIds) {

    /** Copies the list; {@code null} elements are kept, to be reported as REQUIRED. */
    public SeenWeekNews {
        studentIds = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(studentIds)));
    }
}
