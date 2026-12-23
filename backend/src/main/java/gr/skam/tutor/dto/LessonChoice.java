package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotNull;

/**
 * The lesson the teacher pressed a button on, to lock it or to forbid its time.
 *
 * @param lessonId a lesson of a saved timetable: a draft of the latest build, or the active one
 */
public record LessonChoice(@NotNull Long lessonId) {
}
