package gr.skam.tutor.dto;

/**
 * The link of a teacher's student form, as the teacher sees it.
 *
 * @param token the secret part of the link; {@code null} before the form is first opened
 * @param open whether students can fill the form in now
 */
public record FormLink(String token, boolean open) {
}
