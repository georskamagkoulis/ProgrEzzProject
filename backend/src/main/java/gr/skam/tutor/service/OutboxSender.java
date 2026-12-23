package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends the emails of the {@link Outbox}, one after the other, every few seconds.
 *
 * <p>Not {@code @Transactional}: taking an email and forgetting it once sent are two
 * short transactions of {@link Outbox}, so no database connection waits for the mail server.
 */
@Component
class OutboxSender {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxSender.class);

    private final Outbox outbox;
    private final LetterSender letters;
    private final Clock clock;

    OutboxSender(Outbox outbox, LetterSender letters, Clock clock) {
        this.outbox = outbox;
        this.letters = letters;
        this.clock = clock;
    }

    /**
     * Sends what is due. An address that is refused does not hold up the others. Any other
     * failure ends the round: if the mail server is down, the others would each wait for it in
     * vain and lose a try.
     */
    @Scheduled(initialDelayString = "${tutor.outbox.every}",
            fixedDelayString = "${tutor.outbox.every}")
    void sendDue() {
        for (Long id : outbox.due(Instant.now(clock))) {
            Optional<Letter> letter = outbox.take(id, Instant.now(clock));
            if (letter.isPresent() && !send(id, letter.get())) {
                return;
            }
        }
    }

    /** Sends one email; {@code false} if the next ones would most likely fail too. */
    private boolean send(Long id, Letter letter) {
        try {
            letters.send(letter);
        } catch (MailException e) {
            LOG.warn("Email {} could not be sent, {}: {}", id,
                    outbox.isWaiting(id) ? "will be tried again" : "not tried again",
                    MailFailures.kinds(e));
            return MailFailures.concernsOnlyThisEmail(e);
        }
        outbox.sent(id);
        return true;
    }
}
