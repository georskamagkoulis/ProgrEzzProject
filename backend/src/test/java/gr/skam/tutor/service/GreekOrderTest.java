package gr.skam.tutor.service;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GreekOrderTest {

    @Test
    void accentsDoNotMoveANameAheadOfTheAlphabet() {
        List<String> sorted = Stream.of("Άννα", "Ζωή", "Αθηνά", "Βασίλης")
                .sorted(GreekOrder.names())
                .toList();

        assertThat(sorted).containsExactly("Αθηνά", "Άννα", "Βασίλης", "Ζωή");
    }

    @Test
    void regionsSortAsInADictionary() {
        List<String> sorted = Stream.of("Ψυχικό", "Άγιος Δημήτριος", "Αγία Παρασκευή")
                .sorted(GreekOrder.names())
                .toList();

        assertThat(sorted).containsExactly("Αγία Παρασκευή", "Άγιος Δημήτριος", "Ψυχικό");
    }
}
