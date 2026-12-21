package gr.skam.tutor.devdata;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The guard that keeps made-up students out of a real database. No Spring needed. */
class DevDataRunnerTest {

    @Test
    void onlyAnInMemoryH2DatabaseCountsAsInMemory() {
        assertThat(DevDataRunner.isInMemory("jdbc:h2:mem:tutor;MODE=PostgreSQL")).isTrue();
        assertThat(DevDataRunner.isInMemory("jdbc:postgresql://localhost:5432/tutor")).isFalse();
        assertThat(DevDataRunner.isInMemory("jdbc:h2:file:./tutor")).isFalse();
    }

    /** On a real database the dev profile would put made-up students and sign-in codes. */
    @Test
    void theDevProfileDoesNotStartOnARealDatabase() {
        assertThatThrownBy(() -> new DevDataRunner(null, null, null,
                "jdbc:postgresql://localhost:5432/tutor"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("postgresql");
    }
}
