package gr.skam.tutor.dto;

/**
 * A student who does not know how one week is for them.
 *
 * @param id the student's id
 * @param fullName the student's name
 * @param hasChanges {@code false} for a student who was told of changes that hold no more: for
 *                   them the week is as usual again
 */
public record StudentInWeek(Long id, String fullName, boolean hasChanges) {
}
