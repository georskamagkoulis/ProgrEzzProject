package gr.skam.tutor.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** What is deleted after a month, with real commits: the cleanup opens its own transaction. */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedEmailCleanupTest {

    private static final String TEACHER = "email-cleanup@example.gr";
    private static final String ANNA = "anna-cleanup@example.gr";
    /** A Monday, the day of the tests' clock. */
    private static final LocalDate TODAY = LocalDate.of(2026, 9, 7);

    private final EmailCleanup cleanup;
    private final StudentFixtures fixtures;
    private final AdjustmentFixtures adjustments;
    private final JdbcTemplate jdbc;

    private Long annaId;

    CommittedEmailCleanupTest(EmailCleanup cleanup, StudentFixtures fixtures,
            AdjustmentFixtures adjustments, JdbcTemplate jdbc) {
        this.cleanup = cleanup;
        this.fixtures = fixtures;
        this.adjustments = adjustments;
        this.jdbc = jdbc;
    }

    @BeforeEach
    void addAnna() {
        deleteTeacher();
        Long teacherId = fixtures.teacher(TEACHER);
        annaId = fixtures.studentTaking(teacherId, fixtures.subject(teacherId, "Αρχαία"), ANNA);
    }

    @AfterEach
    void deleteTeacher() {
        adjustments.deleteTeacher(TEACHER);
    }

    private void email(String kind, String week, int daysAgo, boolean givenUp) {
        jdbc.update("""
                insert into outgoing_email (student_id, recipient, subject, body, created_at,
                    tries, next_try_at, given_up, kind, about_week)
                values (?, ?, 'x', '', ?, 6, ?, ?, ?, ?)
                """, annaId, ANNA, at(daysAgo), at(daysAgo), givenUp, kind, week);
    }

    private static Object at(int daysAgo) {
        return ServiceTestConfig.NOW.minus(Duration.ofDays(daysAgo)).atOffset(ZoneOffset.UTC);
    }

    private void toldWeek(LocalDate week) {
        jdbc.update("insert into told_week values (?, ?, ?, 'x', ?)", annaId, week, ANNA,
                week.atTime(17, 0));
    }

    private List<String> read(String sql) {
        return jdbc.queryForList(sql, String.class, annaId);
    }

    @Test
    void onlyEmailsGivenUpAMonthAgoAreDeleted() {
        email("PERSONAL_LINK", "", 31, true);
        email("WEEKLY_HOURS", "", 29, true);
        email("WEEK_CHANGES", TODAY.toString(), 31, false);

        cleanup.deleteOld();

        assertThat(read("select kind from outgoing_email where student_id = ? order by kind"))
                .containsExactlyInAnyOrder("WEEKLY_HOURS", "WEEK_CHANGES");
    }

    /** Else the teacher would no longer see that these students were never told. */
    @Test
    void aStudentWhoseEmailIsDeletedDoesNotCountAsTold() {
        LocalDate nextWeek = TODAY.plusWeeks(1);
        jdbc.update("insert into told_hours values (?, ?, 'x')", annaId, ANNA);
        toldWeek(TODAY);
        toldWeek(nextWeek);
        email("WEEKLY_HOURS", "", 31, true);
        email("WEEK_CHANGES", nextWeek.toString(), 31, true);

        cleanup.deleteOld();

        assertThat(read("select address from told_hours where student_id = ?"))
                .containsExactly("");
        assertThat(read("select address from told_week where student_id = ? order by week_start"))
                .containsExactly(ANNA, "");
    }

    @Test
    void whatWasToldOfOldWeeksIsDeleted() {
        toldWeek(TODAY.minusWeeks(5));
        toldWeek(TODAY.minusWeeks(4));

        cleanup.deleteOld();

        assertThat(read("select address from told_week where student_id = ?")).hasSize(1);
    }
}
