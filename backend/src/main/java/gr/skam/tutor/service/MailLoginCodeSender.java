package gr.skam.tutor.service;

import gr.skam.tutor.entity.LoginCode;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Sends codes by email. Outside the dev profile the application needs a mail server. */
@Component
@Profile("!dev")
class MailLoginCodeSender implements LoginCodeSender {

    private static final String SUBJECT = "Κωδικός σύνδεσης";

    private final LetterSender letters;

    MailLoginCodeSender(LetterSender letters) {
        this.letters = letters;
    }

    @Override
    public void send(String email, String code) {
        // The code comes last, and never in the subject: a locked phone shows the subject and
        // the first lines, and mail services keep the subject in their history.
        letters.send(new Letter(email, SUBJECT, String.join("\n",
                "Πιο κάτω είναι ο κωδικός για να συνδεθείς στο πρόγραμμα ιδιαιτέρων.",
                "Ισχύει για " + LoginCode.LIFETIME.toMinutes()
                        + " λεπτά και χρησιμοποιείται μία φορά.",
                "Όποιος τον πάρει μπαίνει στον λογαριασμό σου. Δεν θα σου τον ζητήσουμε ποτέ, ούτε "
                        + "στο τηλέφωνο.",
                "Αν δεν τον ζήτησες εσύ, αγνόησε αυτό το μήνυμα.",
                "",
                "Ο κωδικός σου: " + code)));
    }
}
