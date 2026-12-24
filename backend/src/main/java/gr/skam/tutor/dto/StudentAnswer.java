package gr.skam.tutor.dto;

/**
 * A student's stored answer, with the form to change it in.
 *
 * @param form the choices as they are now
 * @param student the answer, to be changed and sent back whole; {@code null} while
 *                {@code emailToConfirm}, as whoever opened the link may be a stranger whose
 *                address was written by mistake
 * @param confirmed whether the student has confirmed being 15 or older, or that a parent knows;
 *                  if not, as for a student the teacher added, a change must confirm it
 * @param emailToConfirm whether opening this link shows that the email is the student's, and they
 *                       have not confirmed it yet
 */
public record StudentAnswer(StudentFormView form, StudentInput student,
        boolean confirmed, boolean emailToConfirm) {
}
