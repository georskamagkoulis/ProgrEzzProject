package gr.skam.tutor.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;

/** Sends through the mail server of the environment; see application.properties. */
@Component
@Profile("!dev")
class SmtpLetterSender implements LetterSender {

    private final MailSender mail;
    private final String from;

    SmtpLetterSender(MailSender mail, @Value("${tutor.mail.from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    @Override
    public void send(Letter letter) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(letter.to());
        message.setSubject(letter.subject());
        message.setText(letter.text());
        mail.send(message);
    }
}
