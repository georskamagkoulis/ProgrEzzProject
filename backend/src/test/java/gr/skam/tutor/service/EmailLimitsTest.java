package gr.skam.tutor.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import gr.skam.tutor.exception.TooManyEmailsException;
import gr.skam.tutor.web.MovableClock;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** How many emails with a personal link may leave in a day; the forms of all may send 1000. */
class EmailLimitsTest {

    private static final Instant NOW = Instant.parse("2026-09-07T08:00:00Z");
    private static final Duration DAY = Duration.ofHours(24);
    private static final long MARIA = 1;
    private static final long NIKOS = 2;
    private static final String ANNA = "anna@example.gr";

    private final MovableClock clock = new MovableClock(NOW, ZoneId.of("Europe/Athens"));
    private final EmailLimits limits = new EmailLimits(1000, clock);

    /** One email because of a form, to a student with an address of their own. */
    private Optional<Instant> fromForm(EmailLimits counted, long teacherId, long studentId) {
        return counted.countFromForm(teacherId, studentId, "s%d@example.gr".formatted(studentId),
                true);
    }

    private void askForEmails(long teacherId, LongStream studentIds) {
        studentIds.forEach(id -> limits.countFromTeacher(teacherId, id, ANNA));
    }

    private void assertTeacherWaits(long teacherId, long studentId, Duration wait) {
        assertThatThrownBy(() -> limits.countFromTeacher(teacherId, studentId, ANNA))
                .isInstanceOfSatisfying(TooManyEmailsException.class, refused ->
                        assertThat(refused.getRetryAfter()).isEqualTo(wait));
    }

    @Test
    void aStudentGetsThreeADay() {
        for (int i = 0; i < EmailLimits.FORM_TO_STUDENT; i++) {
            assertThat(fromForm(limits, MARIA, 1)).contains(NOW);
        }
        assertThat(fromForm(limits, MARIA, 1)).isEmpty();
        assertThat(fromForm(limits, MARIA, 2)).contains(NOW);

        clock.advance(DAY);
        assertThat(fromForm(limits, MARIA, 1)).contains(NOW.plus(DAY));
    }

    /** Whatever the form, and however many students are made up for the same mailbox. */
    @Test
    void aPersonGetsFiveADayFromAllForms() {
        List<String> addresses = List.of("anna@gmail.com", "anna+1@gmail.com",
                "a.n.n.a@gmail.com", "Anna@Gmail.com", "an.na+x@googlemail.com");
        for (int i = 0; i < addresses.size(); i++) {
            assertThat(limits.countFromForm((long) i, (long) i,
                    addresses.get(i), true)).isPresent();
        }

        assertThat(limits.countFromForm(MARIA, 9L, "anna+9@gmail.com", true)).isEmpty();
        assertThat(limits.countFromForm(MARIA, 10L, "eleni@gmail.com", true)).isPresent();
    }

    @Test
    void aFormSendsAHundredAndFiftyADayAndAnotherIsNotAffected() {
        for (int i = 0; i < EmailLimits.FROM_FORM; i++) {
            assertThat(fromForm(limits, MARIA, i)).isPresent();
        }

        assertThat(fromForm(limits, MARIA, 999)).isEmpty();
        assertThat(fromForm(limits, NIKOS, 1000)).isPresent();
    }

    /** What was refused counts for nobody: the person did not get it. */
    @Test
    void aRefusedEmailDoesNotCountForThePerson() {
        for (int i = 0; i < 10; i++) {
            limits.countFromForm(MARIA, 1L, ANNA, true);
        }

        assertThat(limits.countFromForm(MARIA, 2L, "anna+1@example.gr", true)).isPresent();
        assertThat(limits.countFromForm(MARIA, 3L, "anna+2@example.gr", true)).isPresent();
        assertThat(limits.countFromForm(MARIA, 4L, "anna+3@example.gr", true)).isEmpty();
    }

    /** Teachers whose form nobody abused must not lose their students' emails. */
    @Test
    void whatIsTooManyForAllFormsWaitsForTheFirstDayWithRoom() {
        EmailLimits twoADay = new EmailLimits(2, clock);

        List<Instant> leaveAt = LongStream.range(0, 5)
                .mapToObj(id -> fromForm(twoADay, MARIA, id).orElseThrow())
                .toList();
        assertThat(leaveAt).containsExactly(NOW, NOW, NOW.plus(DAY), NOW.plus(DAY),
                NOW.plus(DAY.multipliedBy(2)));

        // Tomorrow is full already, and the day after has room for one.
        clock.advance(DAY);
        assertThat(fromForm(twoADay, MARIA, 5)).contains(NOW.plus(DAY.multipliedBy(2)));
        assertThat(fromForm(twoADay, MARIA, 6)).contains(NOW.plus(DAY.multipliedBy(3)));

        clock.advance(DAY.multipliedBy(30));
        assertThat(fromForm(twoADay, MARIA, 7)).contains(clock.instant());
    }

    /** It takes no slot from those who wait, and does not count for the student. */
    @Test
    void whatMayNotWaitIsRefusedOnlyWhileAllFormsHaveNoRoom() {
        EmailLimits oneADay = new EmailLimits(1, clock);
        assertThat(oneADay.countFromForm(MARIA, 1L, ANNA, false)).contains(NOW);

        for (int i = 0; i < 5; i++) {
            assertThat(oneADay.countFromForm(MARIA, 2L, "nikos@example.gr", false)).isEmpty();
        }

        assertThat(fromForm(oneADay, MARIA, 3)).contains(NOW.plus(DAY));
        clock.advance(DAY.multipliedBy(2));
        assertThat(oneADay.countFromForm(MARIA, 2L, "nikos@example.gr", false)).isPresent();
    }

    @Test
    void aTeacherSendsAStudentThreeLinksADay() {
        askForEmails(MARIA, LongStream.of(1, 1));
        clock.advance(Duration.ofHours(1));
        askForEmails(MARIA, LongStream.of(1));

        assertTeacherWaits(MARIA, 1, Duration.ofHours(23));
        askForEmails(MARIA, LongStream.of(2));

        clock.advance(Duration.ofHours(23));
        askForEmails(MARIA, LongStream.of(1));
    }

    /** The first three went to nobody. */
    @Test
    void aCorrectedAddressStartsAgain() {
        askForEmails(MARIA, LongStream.of(1, 1, 1));
        assertTeacherWaits(MARIA, 1, DAY);

        assertThatCode(() -> limits.countFromTeacher(MARIA, 1L, "anna.k@example.gr"))
                .doesNotThrowAnyException();
    }

    @Test
    void aTeacherSendsAHundredLinksADay() {
        askForEmails(MARIA, LongStream.range(0, EmailLimits.FROM_TEACHER));

        assertTeacherWaits(MARIA, 999, DAY);
        askForEmails(NIKOS, LongStream.of(1000));
    }

    /** The form's emails and the teacher's do not take from each other. */
    @Test
    void theTeacherCanStillSendWhenTheFormCannot() {
        for (int i = 0; i < 5; i++) {
            fromForm(limits, MARIA, 1);
        }

        assertThatCode(() -> askForEmails(MARIA, LongStream.of(1, 1, 1)))
                .doesNotThrowAnyException();
    }

    @Test
    void aLimitOfNoneIsRefusedAtTheStart() {
        assertThatIllegalArgumentException().isThrownBy(() -> new EmailLimits(0, clock));
    }
}
