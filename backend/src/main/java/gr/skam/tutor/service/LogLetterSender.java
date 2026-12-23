package gr.skam.tutor.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Writes emails to the log, to read them on a developer's machine, whose students are made up. */
@Component
@Profile("dev")
class LogLetterSender implements LetterSender {

    private static final Logger LOG = LoggerFactory.getLogger(LogLetterSender.class);

    @Override
    public void send(Letter letter) {
        LOG.info("Email (dev only) to {}: {}\n{}", letter.to(), letter.subject(), letter.text());
    }
}
