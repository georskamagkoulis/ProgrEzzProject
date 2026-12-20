package gr.skam.tutor.service;

import org.springframework.mail.MailException;

/** Carries a sign-in code to a teacher. */
public interface LoginCodeSender {

    /**
     * Sends a code.
     *
     * @param email the teacher's address
     * @param code the eight digits
     * @throws MailException if it cannot be handed over
     */
    void send(String email, String code);
}
