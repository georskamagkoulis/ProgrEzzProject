package gr.skam.tutor.config;

import gr.skam.tutor.engine.CpSatRearranger;
import gr.skam.tutor.engine.CpSatScheduler;
import gr.skam.tutor.engine.Rearranger;
import gr.skam.tutor.engine.Scheduler;
import gr.skam.tutor.engine.SolverCheck;
import gr.skam.tutor.engine.SolverProbe;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Makes the Spring-free engine classes available as beans.
 *
 * <p>The engine package has no Spring annotations on purpose; this class is the one place
 * that decides which implementation the rest of the application receives.
 */
@Configuration(proxyBeanMethods = false)
class SolverConfig {

    @Bean
    SolverProbe solverProbe() {
        return new SolverCheck();
    }

    /** Stateless, so one instance serves every request. */
    @Bean
    Scheduler scheduler() {
        return new CpSatScheduler();
    }

    /** Stateless as well. */
    @Bean
    Rearranger rearranger() {
        return new CpSatRearranger();
    }
}
