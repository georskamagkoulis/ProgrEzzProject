package gr.skam.tutor.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the one clock the application reads time from.
 *
 * <p>Code asks for {@code Instant.now(clock)}, never {@code Instant.now()}, so tests can
 * replace this bean with a fixed clock and get the same result on every run.
 */
@Configuration(proxyBeanMethods = false)
class TimeConfig {

    /** Teachers and students are in Greece; weekly times are local Greek time. */
    static final ZoneId ATHENS = ZoneId.of("Europe/Athens");

    @Bean
    Clock clock() {
        return Clock.system(ATHENS);
    }
}
