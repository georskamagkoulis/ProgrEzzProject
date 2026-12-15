package gr.skam.tutor;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Stage 0 smoke test from the project brief: proves that Maven compiles and runs JUnit 5
 * tests at all, before any real code is involved.
 */
class HelloTest {

    @Test
    void saysHello() {
        String greeting = "hello";

        assertThat(greeting).isEqualTo("hello");
    }
}
