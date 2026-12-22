package gr.skam.tutor.dto;

import jakarta.validation.constraints.NotNull;

/**
 * The teacher's choice of the timetable to use for the year.
 *
 * @param timetableId a draft of the latest build, or the active timetable
 * @param rebuildAccepted {@code true} once the teacher has seen that the timetable needs
 *                        rebuilding and chooses it anyway; required, since a missing value
 *                        makes the body unreadable (400 {@code BAD_REQUEST})
 */
public record ActivationInput(@NotNull Long timetableId, boolean rebuildAccepted) {
}
