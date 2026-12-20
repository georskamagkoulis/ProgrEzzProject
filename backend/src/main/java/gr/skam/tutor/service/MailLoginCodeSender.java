package gr.skam.tutor.service;

import gr.skam.tutor.entity.LoginCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;

/** Sends codes by email. Outside the dev profile the application needs a mail server. */
@Component
@Profile("!dev")
class MailLoginCodeSender implements LoginCodeSender {

    private final MailSender mail;
    private final String from;

    MailLoginCodeSender(MailSender mail, @Value("${tutor.mail.from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    @Override
    public void send(String email, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        // The code comes first: it can be read from the notification, without opening the mail.
        message.setSubject(code + " είναι ο κωδικός σύνδεσής σου");
        message.setText(String.join("\n",
                "Ο κωδικός σύνδεσής σου είναι: " + code,
                "",
                "Ισχύει για " + LoginCode.LIFETIME.toMinutes()
                        + " λεπτά και χρησιμοποιείται μία φορά.",
                "Μην τον δώσεις σε κανέναν. Αν δεν τον ζήτησες εσύ, αγνόησε αυτό το μήνυμα."));
        mail.send(message);
    }
}
