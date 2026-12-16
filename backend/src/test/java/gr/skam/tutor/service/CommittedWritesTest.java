package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static gr.skam.tutor.service.StudentFixtures.window;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Write services with real commits, the way the app will call them.
 *
 * <p>Other service tests run inside one test transaction that is rolled back at the end, so
 * every call joins it and nothing reaches the database for real. Here the test runs outside
 * any transaction ({@link Propagation#NOT_SUPPORTED}): each service call opens, commits or
 * rolls back its own. That is the only way to see what a commit or a rollback leaves behind.
 *
 * <p>The data is committed into the database every test class shares, so each test deletes
 * its teacher before and after; the schema's {@code on delete cascade} removes the rest.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedWritesTest {

    private static final String EMAIL = "committed-writes@example.gr";

    private static final WeekInput MONDAY_WEEK = new WeekInput(
            List.of(window(DayOfWeek.MONDAY, "16:00", "20:00")), List.of(), List.of());
    private static final WeekInput FRIDAY_WEEK = new WeekInput(
            List.of(window(DayOfWeek.FRIDAY, "17:00", "19:00")), List.of(), List.of());
    private static final List<WeeklyInterval> MONDAY_HOURS = List.of(new WeeklyInterval(
            DayOfWeek.MONDAY, LocalTime.of(16, 0), LocalTime.of(20, 0)));

    private final WeekService weeks;
    private final StudentFixtures fixtures;
    private final TeacherRepository teacherRecords;
    private final TransactionTemplate transaction;

    private Long teacherId;

    CommittedWritesTest(WeekService weeks, StudentFixtures fixtures,
            TeacherRepository teacherRecords, PlatformTransactionManager transactionManager) {
        this.weeks = weeks;
        this.fixtures = fixtures;
        this.teacherRecords = teacherRecords;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void createTeacher() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        weeks.replaceWeek(teacherId, MONDAY_WEEK);
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    @Test
    void aSecondWeekReplacesTheCommittedOne() {
        weeks.replaceWeek(teacherId, FRIDAY_WEEK);

        assertThat(weeks.offeredHours(teacherId)).containsExactly(new WeeklyInterval(
                DayOfWeek.FRIDAY, LocalTime.of(17, 0), LocalTime.of(19, 0)));
    }

    @Test
    void theSameWeekTwiceGivesTheSameHoursNotTwice() {
        weeks.replaceWeek(teacherId, MONDAY_WEEK);

        assertThat(weeks.offeredHours(teacherId)).isEqualTo(MONDAY_HOURS);
    }

    /**
     * Shows that the week is checked before anything is written: no rollback is needed,
     * because the old week was never deleted. The rollback case is the next test.
     */
    @Test
    void anInvalidWeekIsRefusedBeforeTheCommittedWeekIsTouched() {
        WeekInput backwards = new WeekInput(
                List.of(window(DayOfWeek.FRIDAY, "19:00", "17:00")), List.of(), List.of());

        assertThatThrownBy(() -> weeks.replaceWeek(teacherId, backwards))
                .isInstanceOf(InvalidScheduleDataException.class);
        assertThat(weeks.offeredHours(teacherId)).isEqualTo(MONDAY_HOURS);
    }

    /**
     * The service joins the caller's transaction (propagation REQUIRED), so a failure after
     * it, still inside that transaction, undoes both the delete and the insert of the
     * replacement: the old week comes back whole, never an empty week.
     */
    @Test
    void aFailureLaterInTheSameTransactionRestoresTheOldWeek() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> replaceWeekThenFail()))
                .isInstanceOf(IllegalStateException.class);

        assertThat(weeks.offeredHours(teacherId)).isEqualTo(MONDAY_HOURS);
    }

    private void replaceWeekThenFail() {
        weeks.replaceWeek(teacherId, FRIDAY_WEEK);
        throw new IllegalStateException("fails after the week was replaced");
    }

    /**
     * The school's region is set on the teacher through a reference: only a real commit and a
     * read in a new transaction show that the change was flushed, not just cached.
     */
    @Test
    void theSchoolsRegionIsCommittedAndClearedWithTheSchoolsHours() {
        Long kypseli = fixtures.regionId("Κυψέλη");
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.MONDAY, "16:00", "20:00")),
                List.of(window(DayOfWeek.MONDAY, "17:00", "18:00")), List.of(), kypseli));

        assertThat(weeks.schoolRegion(teacherId)).contains(new RegionOption(kypseli, "Κυψέλη"));

        weeks.replaceWeek(teacherId, MONDAY_WEEK);

        assertThat(weeks.schoolRegion(teacherId)).isEmpty();
    }
}
