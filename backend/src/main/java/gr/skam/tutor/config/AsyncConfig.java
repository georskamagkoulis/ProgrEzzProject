package gr.skam.tutor.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Lets methods marked {@code @Async} run on Spring Boot's own pool of background threads. */
@Configuration(proxyBeanMethods = false)
@EnableAsync
class AsyncConfig {
}
