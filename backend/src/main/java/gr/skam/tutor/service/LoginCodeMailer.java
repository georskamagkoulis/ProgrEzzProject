package gr.skam.tutor.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends each new code after the transaction that stored it commits, on another thread: the
 * teacher can never receive a code that was rolled back, no database connection waits for the
 * mail server, and the time of the answer does not show that an email went out.
 */
@Component
class LoginCodeMailer {

    private static final Logger LOG = LoggerFactory.getLogger(LoginCodeMailer.class);

    private final LoginCodeSender sender;

    LoginCodeMailer(LoginCodeSender sender) {
        this.sender = sender;
    }

    @Async
    @TransactionalEventListener
    void send(LoginCodeIssued issued) {
        try {
            sender.send(issued.email(), issued.code());
        } catch (MailException e) {
            // Only the kinds of failure: the messages may hold the address. The teacher asks for
            // another code after a minute.
            LOG.error("A sign-in code could not be sent: {}, caused by {}",
                    e.getClass().getSimpleName(),
                    e.getMostSpecificCause().getClass().getSimpleName());
        }
    }
}
