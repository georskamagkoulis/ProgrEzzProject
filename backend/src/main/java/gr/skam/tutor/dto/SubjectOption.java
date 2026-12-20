package gr.skam.tutor.dto;

/**
 * One of a teacher's subjects in a pick list.
 *
 * @param id the subject's id, to submit
 * @param name the subject's name, to show
 */
public record SubjectOption(Long id, String name) {
}
