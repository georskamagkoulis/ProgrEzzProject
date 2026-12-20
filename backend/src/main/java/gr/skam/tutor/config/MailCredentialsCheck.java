package gr.skam.tutor.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Stops the start when the user or password of the mail server is missing. Spring Boot alone
 * would start, with the text {@code ${SPRING_MAIL_USERNAME}} as the user name, and no teacher
 * would ever receive a code. {@code @Value} is strict about a variable that is not set.
 */
@Component
@Profile("!dev")
class MailCredentialsCheck {

    MailCredentialsCheck(@Value("${spring.mail.username}") String username,
            @Value("${spring.mail.password}") String password) {
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalStateException(
                    "SPRING_MAIL_USERNAME and SPRING_MAIL_PASSWORD must not be empty");
        }
    }
}
