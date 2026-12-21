package gr.skam.tutor.devdata;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The guard that keeps made-up students out of a real database. No Spring needed. */
class DevDataRunnerTest {

    @Test
    void onlyAnInMemoryH2DatabaseCountsAsInMemory() {
        assertThat(DevDataRunner.isInMemory("jdbc:h2:mem:tutor;MODE=PostgreSQL")).isTrue();
        assertThat(DevDataRunner.isInMemory("jdbc:postgresql://localhost:5432/tutor")).isFalse();
        assertThat(DevDataRunner.isInMemory("jdbc:h2:file:./tutor")).isFalse();
    }

    /**
     * With a real database the runner must return before touching the dev data. It gets no
     * DevData or schedule service at all here, so reaching {@code load()} would throw
     * NullPointerException.
     */
    @Test
    void aRealDatabaseGetsNoDevData() {
        DevDataRunner runner = new DevDataRunner(null, null, null,
                "jdbc:postgresql://localhost:5432/tutor");

        assertThatCode(() -> runner.run(new DefaultApplicationArguments()))
                .doesNotThrowAnyException();
    }
}
