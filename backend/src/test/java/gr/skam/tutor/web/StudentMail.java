package gr.skam.tutor.web;

import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import gr.skam.tutor.entity.EmailKind;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** The emails waiting to leave for students, as tests never send any; one for each kind. */
final class StudentMail {

    private static final Pattern PERSONAL_LINK = Pattern.compile("/answer#(\\S+)");

    private static final String ADDRESS = "address";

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

    /** The text of the email with the changes of one week to this address; empty if none. */
    Optional<String> weekTo(String address, LocalDate weekStart) {
        return jdbc.sql("""
                select body from outgoing_email
                where recipient = :address and kind = 'WEEK_CHANGES' and about_week = :week
                """).param(ADDRESS, address).param("week", weekStart.toString())
                .query(String.class).optional();
    }

    /** How many emails with the personal link wait for this address. */
    int linksTo(String address) {
        return jdbc.sql("""
                select count(*) from outgoing_email
                where recipient = :address and kind = 'PERSONAL_LINK'
                """).param(ADDRESS, address).query(Integer.class).single();
    }

    private Optional<String> text(String address, EmailKind kind) {
        return jdbc.sql("""
                select body from outgoing_email where recipient = :address and kind = :kind
                """).param(ADDRESS, address).param("kind", kind.name())
                .query(String.class).optional();
    }

    /** As the sender does when it has tried an email to this address for the last time. */
    void giveUp(String address, EmailKind kind) {
        assertThat(jdbc.sql("""
                update outgoing_email set given_up = true, body = ''
                where recipient = :address and kind = :kind
                """).param(ADDRESS, address).param("kind", kind.name())
                .update()).isEqualTo(1);
    }

    /** The secret part of the personal link in it. */
    String linkTo(String address) {
        Matcher link = PERSONAL_LINK.matcher(textTo(address));
        assertThat(link.find()).isTrue();
        return link.group(1);
    }
}
