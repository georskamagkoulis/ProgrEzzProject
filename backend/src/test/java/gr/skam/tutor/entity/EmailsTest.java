package gr.skam.tutor.entity;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Which addresses count as the same person. */
class EmailsTest {

    @ParameterizedTest
    @CsvSource({
        "Anna@Example.gr,           anna@example.gr",
        "anna+lessons@example.gr,   anna@example.gr",
        "anna+a+b@example.gr,       anna@example.gr",
        "an.na@example.gr,          an.na@example.gr",
        "an.na+1@gmail.com,         anna@gmail.com",
        "a.nna@googlemail.com,      anna@gmail.com",
        "+anna@example.gr,          +anna@example.gr",
        "not an address,            not an address"
    })
    void addressesOfOneMailboxAreOnePerson(String address, String person) {
        assertThat(Emails.person(address)).isEqualTo(person);
    }
}
