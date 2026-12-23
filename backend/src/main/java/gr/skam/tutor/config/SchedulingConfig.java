package gr.skam.tutor.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Runs methods marked {@code @Scheduled}, on a thread of their own, apart from {@code @Async}. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {
}
