package gr.skam.tutor.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Writes codes to the log, to sign in on a developer's machine without a mail server. */
@Component
@Profile("dev")
class LogLoginCodeSender implements LoginCodeSender {

    private static final Logger LOG = LoggerFactory.getLogger(LogLoginCodeSender.class);

    @Override
    public void send(String email, String code) {
        LOG.info("Sign-in code (dev only): {}", code);
    }
}
