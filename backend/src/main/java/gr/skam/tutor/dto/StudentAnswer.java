package gr.skam.tutor.dto;

/**
 * A student's stored answer, with the form to change it in.
 *
 * @param form the choices as they are now
 * @param student the answer, to be changed and sent back whole
 */
public record StudentAnswer(StudentFormView form, StudentInput student) {
}
