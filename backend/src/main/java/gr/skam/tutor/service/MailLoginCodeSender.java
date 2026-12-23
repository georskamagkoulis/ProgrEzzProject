package gr.skam.tutor.service;

import gr.skam.tutor.entity.LoginCode;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Sends codes by email. Outside the dev profile the application needs a mail server. */
@Component
@Profile("!dev")
class MailLoginCodeSender implements LoginCodeSender {

    private final LetterSender letters;

    MailLoginCodeSender(LetterSender letters) {
        this.letters = letters;
    }

    @Override
    public void send(String email, String code) {
        // The code comes first: it can be read from the notification, without opening the mail.
        letters.send(new Letter(email, code + " είναι ο κωδικός σύνδεσής σου", String.join("\n",
                "Ο κωδικός σύνδεσής σου είναι: " + code,
                "",
                "Ισχύει για " + LoginCode.LIFETIME.toMinutes()
                        + " λεπτά και χρησιμοποιείται μία φορά.",
                "Μην τον δώσεις σε κανέναν. Αν δεν τον ζήτησες εσύ, αγνόησε αυτό το μήνυμα.")));
    }
}
