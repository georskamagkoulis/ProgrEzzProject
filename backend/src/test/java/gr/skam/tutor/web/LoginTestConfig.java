package gr.skam.tutor.web;

import java.time.Instant;
import java.time.ZoneId;

import gr.skam.tutor.service.SameThreadBuilds;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * The whole application, with a clock that tests move, a mailbox that they read, and builds
 * that end before the request that starts them.
 */
@TestConfiguration(proxyBeanMethods = false)
@Import({LoginSteps.class, SameThreadBuilds.class})
class LoginTestConfig {

    @Bean
    @Primary
    MovableClock movableClock() {
        return new MovableClock(Instant.parse("2026-09-07T08:00:00Z"),
                ZoneId.of("Europe/Athens"));
    }

    @Bean
    @Primary
    CodeInbox codeInbox() {
        return new CodeInbox();
    }
}
