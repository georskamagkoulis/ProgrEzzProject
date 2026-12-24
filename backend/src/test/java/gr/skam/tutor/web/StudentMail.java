package gr.skam.tutor.web;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import gr.skam.tutor.entity.EmailKind;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** The emails waiting to leave for students, as tests never send any; one for each kind. */
final class StudentMail {

    private static final Pattern PERSONAL_LINK = Pattern.compile("/answer#(\\S+)");

    private final JdbcClient jdbc;

    StudentMail(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The text of the email with the personal link to this address. */
    String textTo(String address) {
        return text(address, EmailKind.PERSONAL_LINK).orElseThrow();
    }

    /** The text of the email with the weekly hours to this address; empty if there is none. */
    Optional<String> hoursTo(String address) {
        return text(address, EmailKind.WEEKLY_HOURS);
    }

    private Optional<String> text(String address, EmailKind kind) {
        return jdbc.sql("""
                select body from outgoing_email where recipient = :address and kind = :kind
                """).param("address", address).param("kind", kind.name())
                .query(String.class).optional();
    }

    /** As the sender does when it has tried the hours to this address for the last time. */
    void giveUpHoursTo(String address) {
        assertThat(jdbc.sql("""
                update outgoing_email set given_up = true, body = ''
                where recipient = :address and kind = :kind
                """).param("address", address).param("kind", EmailKind.WEEKLY_HOURS.name())
                .update()).isEqualTo(1);
    }

    /** The secret part of the personal link in it. */
    String linkTo(String address) {
        Matcher link = PERSONAL_LINK.matcher(textTo(address));
        assertThat(link.find()).isTrue();
        return link.group(1);
    }
}
