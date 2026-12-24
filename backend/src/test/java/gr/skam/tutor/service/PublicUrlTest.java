package gr.skam.tutor.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** Which addresses let the application start, and the links made from them. */
class PublicUrlTest {

    private static final String LOCAL = "tutor.public-url=http://localhost:8080";

    // The auto-configuration is what makes @Value strict in the whole application too.
    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withUserConfiguration(PublicUrl.class);

    @ParameterizedTest
    @ValueSource(strings = {"https://example.gr", "https://example.gr/"})
    void theSecretFollowsTheHash(String url) {
        application.withPropertyValues("tutor.public-url=" + url).run(context ->
                assertThat(context.getBean(PublicUrl.class).personalLink("secret"))
                        .isEqualTo("https://example.gr/answer#secret"));
    }

    /** The last is this computer: in production every link would open the student's own. */
    @ParameterizedTest
    @ValueSource(strings = {"tutor.public-url=http://example.gr", "tutor.public-url=", LOCAL})
    void refusesAnAddressThatIsNotSecure(String property) {
        application.withPropertyValues(property).run(context -> assertThat(context)
                .getFailure().hasRootCauseInstanceOf(IllegalStateException.class));
    }

    /** As in application.properties when the environment variable is not set. */
    @Test
    void refusesAVariableThatIsNotSet() {
        application.withPropertyValues("tutor.public-url=${NOT_SET_FOR_THIS_TEST}")
                .run(context -> assertThat(context).getFailure()
                        .hasStackTraceContaining("NOT_SET_FOR_THIS_TEST"));
    }

    @Test
    void theDevProfileMayUseThisComputer() {
        application.withPropertyValues("spring.profiles.active=dev", LOCAL)
                .run(context -> assertThat(context).hasNotFailed());
    }
}
