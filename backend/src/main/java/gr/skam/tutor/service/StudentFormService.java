package gr.skam.tutor.service;

import gr.skam.tutor.dto.AnswerLink;
import gr.skam.tutor.dto.FormAnswer;
import gr.skam.tutor.dto.StudentAnswer;
import gr.skam.tutor.dto.StudentFormView;
import gr.skam.tutor.exception.FormBusyException;
import gr.skam.tutor.exception.FormFullException;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.TooManyEmailsException;

/**
 * What students do without an account, with a link only: fill in their teacher's form, and later
 * change their own answer.
 *
 * <p>Every argument must be non-null; a {@code null} is a programming error and throws
 * {@link NullPointerException}.
 */
public interface StudentFormService {

    /**
     * Returns the form of a teacher's link.
     *
     * @param formToken the secret part of the teacher's link
     * @return the teacher's name and the choices
     * @throws ResourceNotFoundException if the link is unknown, replaced or closed, all alike
     */
    StudentFormView form(String formToken);

    /**
     * Adds the student who filled in the form and emails them their personal link. If a student
     * of the teacher has this email already, their answer stays as it was and the email says
     * so. The caller cannot tell the two apart, and must not: it would show who has lessons.
     *
     * @param formToken the secret part of the teacher's link
     * @param answer the answer; its student must not be {@code null}
     * @throws ResourceNotFoundException if the link is unknown, replaced or closed
     * @throws FormFullException if the teacher has as many students as the form accepts
     * @throws FormBusyException if the form took as many answers as it may in an hour
     * @throws InvalidScheduleDataException listing every problem, as
     *         {@link StudentService#register} does, except an email that is a student's
     *         already, and {@code confirmed} if it is not true
     */
    void submit(String formToken, FormAnswer answer);

    /**
     * Returns a student's stored answer. Works also while the form is closed.
     *
     * @param answerToken the secret part of the student's personal link
     * @return the answer and the choices as they are now
     * @throws ResourceNotFoundException if the link is unknown or was replaced
     */
    StudentAnswer answer(String answerToken);

    /**
     * Replaces a student's answer. The timetable stays as it is; the teacher sees that the
     * student changed something since. Sending the same answer again changes nothing, but is
     * checked all the same: the teacher's hours may have changed in the meantime.
     *
     * @param answerToken the secret part of the student's personal link
     * @param answer the whole new answer, with the same region and email; its student
     *               must not be {@code null}
     * @throws ResourceNotFoundException if the link is unknown or was replaced, or it was
     *         emailed and the email is not confirmed yet: a stranger may hold it
     * @throws InvalidScheduleDataException listing every problem; the region and the
     *         email cannot change, and a student who never confirmed must do it now
     */
    void change(String answerToken, FormAnswer answer);

    /**
     * Confirms that a student's email is theirs. Does nothing if the link was not emailed or
     * the email is confirmed already.
     *
     * @param answerToken the secret part of the student's personal link
     * @throws ResourceNotFoundException if the link is unknown or was replaced
     */
    void confirmEmail(String answerToken);

    /**
     * Makes a new personal link for the teacher to hand to a student who lost theirs; the old
     * one stops working. This link does not confirm the student's email.
     *
     * @param teacherId the teacher who asks
     * @param studentId the student
     * @return the new link
     * @throws ResourceNotFoundException if the student does not exist or is another teacher's
     */
    AnswerLink renewAnswerLink(Long teacherId, Long studentId);

    /**
     * Emails a student a new personal link, which also confirms their email; the old one stops
     * working.
     *
     * @param teacherId the teacher who asks
     * @param studentId the student
     * @throws ResourceNotFoundException if the student does not exist or is another teacher's
     * @throws TooManyEmailsException if the student, or all the students together, had too many
     *         such emails today; the last link stays
     */
    void emailAnswerLink(Long teacherId, Long studentId);
}
