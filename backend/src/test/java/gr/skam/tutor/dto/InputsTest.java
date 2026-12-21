package gr.skam.tutor.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What is left of a name or an email that someone typed. */
class InputsTest {

    @Test
    void charactersNobodySeesAreLeftOut() {
        assertThat(Inputs.strip("\u202EΝίκος")).isEqualTo("Νίκος");
        assertThat(Inputs.strip("Νί\u200Bκος\u200D")).isEqualTo("Νίκος");
        assertThat(Inputs.strip("Νίκος\u0085\u2028")).isEqualTo("Νίκος");
        assertThat(Inputs.strip("Νίκος\uD800")).isEqualTo("Νίκος");
    }

    /** An iPhone and an Android phone may send the same accented letter differently. */
    @Test
    void accentedLettersAreComposedAndSurroundingSpacesRemoved() {
        assertThat(Inputs.strip(" \u0391\u0301ννα ")).isEqualTo("\u0386ννα");
    }

    @Test
    void spacesInsideAndNullStay() {
        assertThat(Inputs.strip("Άννα Παπά")).isEqualTo("Άννα Παπά");
        assertThat(Inputs.strip(null)).isNull();
    }
}
