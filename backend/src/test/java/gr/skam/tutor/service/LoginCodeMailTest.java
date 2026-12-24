package gr.skam.tutor.service;

import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The email that carries a sign-in code, without a mail server. */
class LoginCodeMailTest {

    private static final String TEACHER = "maria@example.gr";
    private static final String CODE = "01234567";

    /** Keeps the last message instead of sending it. */
    private static final class KeepingMailSender implements MailSender {

        private SimpleMailMessage last = new SimpleMailMessage();

        @Override
        public void send(SimpleMailMessage... messages) {
            last = messages[messages.length - 1];
        }
    }

    private static void refuse(String email, String code) {
        throw new MailSendException("Cannot send " + code + " to " + email);
    }

    /** The subject and the first lines show on a locked phone, so the code is in neither. */
    @Test
    void theMailGoesToTheTeacherWithTheCodeOnlyAtTheEndOfTheText() {
        KeepingMailSender mail = new KeepingMailSender();

        new MailLoginCodeSender(new SmtpLetterSender(mail, "app@example.gr"))
                .send(TEACHER, CODE);

        assertThat(mail.last.getTo()).containsExactly(TEACHER);
        assertThat(mail.last.getFrom()).isEqualTo("app@example.gr");
        assertThat(mail.last.getSubject()).isNotBlank().doesNotContain(CODE);
        assertThat(mail.last.getText()).contains("10 λεπτά").endsWith(CODE)
                .containsOnlyOnce(CODE);
    }

    @Test
    void aMailServerThatIsDownDoesNotBreakTheMailer() {
        LoginCodeMailer mailer = new LoginCodeMailer(LoginCodeMailTest::refuse);

        assertThatCode(() -> mailer.send(new LoginCodeIssued(TEACHER, CODE)))
                .doesNotThrowAnyException();
    }

    @Test
    void theEventNeverShowsTheCode() {
        assertThat(new LoginCodeIssued(TEACHER, CODE).toString())
                .doesNotContain(CODE).doesNotContain(TEACHER);
        assertThat(new Letter(TEACHER, CODE, CODE).toString())
                .doesNotContain(CODE).doesNotContain(TEACHER);
    }
}
