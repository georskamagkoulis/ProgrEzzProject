package gr.skam.tutor.service;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Runs each build on the thread of the request that started it, so that an API test reads the
 * finished build at once, with no waiting. The real queue is tested in
 * {@link ThreadBuildQueueTest}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SameThreadBuilds {

    @Bean
    @Primary
    BuildQueue sameThreadBuildQueue() {
        return Runnable::run;
    }
}
