package gr.skam.tutor.web;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** The emails waiting to leave for students, as tests never send any; one for each kind. */
final class StudentMail {

    private static final Pattern PERSONAL_LINK = Pattern.compile("/answer#(\\S+)");

    private final JdbcClient jdbc;

    StudentMail(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The text of the only email to this address. */
    String textTo(String address) {
        return jdbc.sql("select body from outgoing_email where recipient = :address")
                .param("address", address).query(String.class).single();
    }

    /** The secret part of the personal link in it. */
    String linkTo(String address) {
        Matcher link = PERSONAL_LINK.matcher(textTo(address));
        assertThat(link.find()).isTrue();
        return link.group(1);
    }
}
