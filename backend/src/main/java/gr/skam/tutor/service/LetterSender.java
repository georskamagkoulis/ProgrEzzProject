package gr.skam.tutor.service;

import org.springframework.mail.MailException;

/** Hands emails to a mail server, or to what stands in for one. */
interface LetterSender {

    /**
     * Sends an email. Returning means that the mail server took it, not that it arrived.
     *
     * @throws MailException if it was not taken, or the server did not say so in time
     */
    void send(Letter letter);
}
