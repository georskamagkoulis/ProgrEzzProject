package gr.skam.tutor.dto;

/**
 * A student's stored answer, with the form to change it in.
 *
 * @param form the choices as they are now
 * @param student the answer, to be changed and sent back whole
 * @param confirmed whether the student has confirmed being 15 or older, or that a parent knows;
 *                  if not, as for a student the teacher added, a change must confirm it
 */
public record StudentAnswer(StudentFormView form, StudentInput student,
        boolean confirmed) {
}
