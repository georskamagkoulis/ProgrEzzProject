package gr.skam.tutor.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** Which mail settings let the application start. */
class MailCredentialsCheckTest {

    // The auto-configuration is what makes @Value strict in the whole application too.
    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withUserConfiguration(MailCredentialsCheck.class);

    @Test
    void startsWithAUserAndAPassword() {
        application.withPropertyValues("spring.mail.username=app", "spring.mail.password=unused")
                .run(context -> assertThat(context).hasNotFailed());
    }

    /** As in application.properties when the environment variable is not set. */
    @Test
    void refusesAVariableThatIsNotSet() {
        application.withPropertyValues("spring.mail.username=${NOT_SET_FOR_THIS_TEST}",
                        "spring.mail.password=unused")
                .run(context -> assertThat(context).getFailure()
                        .hasStackTraceContaining("NOT_SET_FOR_THIS_TEST"));
    }

    @Test
    void refusesAnEmptyPassword() {
        application.withPropertyValues("spring.mail.username=app", "spring.mail.password=")
                .run(context -> assertThat(context).getFailure()
                        .hasRootCauseInstanceOf(IllegalStateException.class));
    }

    @Test
    void theDevProfileNeedsNeither() {
        application.withPropertyValues("spring.profiles.active=dev")
                .run(context -> assertThat(context).hasNotFailed());
    }
}
