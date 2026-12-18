package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotNull;

/**
 * A lesson of the active timetable that does not take place this week, as submitted.
 *
 * <p>A student who misses a group lesson that goes on without them is not a cancellation.
 *
 * @param lessonId the lesson, as {@link TimetableLesson#id} gives it
 * @param makeUp whether the whole lesson is to be made up on another day of the week
 */
public record CancellationInput(@NotNull Long lessonId, @NotNull Boolean makeUp) {
}
