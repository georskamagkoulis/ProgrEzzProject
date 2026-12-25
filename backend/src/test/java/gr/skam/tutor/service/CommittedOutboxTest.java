package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;

import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.entity.OutgoingEmail;
import gr.skam.tutor.entity.Student;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The emails of Άννα and Νίκος, with real commits and a mail server that refuses the addresses
 * the test tells it to. An email is tried 0, 1, 6, 36, 156 and 516 minutes after it was put.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ExtendWith(OutputCaptureExtension.class)
class CommittedOutboxTest {

    private static final String TEACHER = "committed-outbox@example.gr";
    private static final String ANNA = "anna-outbox@example.gr";
    private static final String NIKOS = "nikos-outbox@example.gr";
    private static final List<Integer> TRIES_AT = List.of(0, 1, 6, 36, 156, 516);

    private final Outbox outbox;
    private final OutboxFixtures emails;
    private final StudentService students;
    private final StudentFixtures fixtures;
    private final AdjustmentFixtures adjustments;

    private final FakeMailServer server = new FakeMailServer();
    private Long teacherId;
    private Long annaId;
    private Long nikosId;

    CommittedOutboxTest(Outbox outbox, OutboxFixtures emails, StudentService students,
            StudentFixtures fixtures, AdjustmentFixtures adjustments) {
        this.outbox = outbox;
        this.emails = emails;
        this.students = students;
        this.fixtures = fixtures;
        this.adjustments = adjustments;
    }

    @BeforeEach
    void addStudents() {
        deleteTeacher();
        teacherId = fixtures.teacher(TEACHER);
        Long subjectId = fixtures.subject(teacherId, "Αρχαία");
        annaId = fixtures.studentTaking(teacherId, subjectId, ANNA);
        nikosId = fixtures.studentTaking(teacherId, subjectId, NIKOS);
    }

    @AfterEach
    void deleteTeacher() {
        adjustments.deleteTeacher(TEACHER);
    }

    /** One round of the sender, this many minutes after the emails were put. */
    private void sendAfterMinutes(int minutes) {
        Instant now = ServiceTestConfig.NOW.plus(Duration.ofMinutes(minutes));
        new OutboxSender(outbox, server, Clock.fixed(now, ZoneOffset.UTC)).sendDue();
    }

    /** Lets every try but the last fail. */
    private void failUntilTheLastTry() {
        server.refuse(ANNA);
        emails.putAndCommit(annaId);
        TRIES_AT.subList(0, TRIES_AT.size() - 1).forEach(this::sendAfterMinutes);
        server.refuseNobody();
    }

    /** Runs a round and tells whether an email was tried in it. */
    private boolean triesAfterMinutes(int minutes) {
        int before = server.tryCount();
        sendAfterMinutes(minutes);
        return server.tryCount() > before;
    }

    private List<OutgoingEmail> waiting() {
        return emails.waiting(List.of(annaId, nikosId));
    }

    @Test
    void everyEmailLeavesOnceAndIsForgotten() {
        emails.putAndCommit(annaId);
        emails.putAndCommit(nikosId);

        sendAfterMinutes(0);
        sendAfterMinutes(600);

        assertThat(server.takenAddresses()).containsExactly(ANNA, NIKOS);
        assertThat(waiting()).isEmpty();
    }

    @Test
    void anEmailExistsOnlyIfItsChangeIsSaved() {
        emails.putAndRollBack(annaId);
        assertThat(waiting()).isEmpty();

        Student anna = emails.student(annaId);
        assertThatThrownBy(() -> emails.put(anna))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void aFailedEmailIsTriedAgainOnlyWhenItsWaitIsOver() {
        server.refuse(ANNA);
        emails.putAndCommit(annaId);
        sendAfterMinutes(0);
        server.refuseNobody();

        sendAfterMinutes(0);
        assertThat(server.takenAddresses()).isEmpty();

        sendAfterMinutes(1);
        assertThat(server.takenAddresses()).containsExactly(ANNA);
        assertThat(waiting()).isEmpty();
    }

    /** A server that is down costs only the first email a try; the other leaves at once after. */
    @Test
    void aServerThatIsDownEndsTheRound() {
        emails.putAndCommit(annaId);
        emails.putAndCommit(nikosId);

        server.setDown(true);
        sendAfterMinutes(0);
        server.setDown(false);
        sendAfterMinutes(0);

        assertThat(server.takenAddresses()).containsExactly(NIKOS);
    }

    @Test
    void aRefusedAddressDoesNotHoldUpTheOthers(CapturedOutput log) {
        server.refuse(ANNA);
        emails.putAndCommit(annaId);
        emails.putAndCommit(nikosId);

        sendAfterMinutes(0);

        assertThat(server.takenAddresses()).containsExactly(NIKOS);
        assertThat(log.getAll()).contains("will be tried again: MailSendException, caused by "
                + "SendFailedException").doesNotContain("Refused " + ANNA);
    }

    /** One round just before each try is due and one when it is, then one long after. */
    @Test
    void anEmailIsTriedSixTimesWithGrowingWaits(CapturedOutput log) {
        server.refuse(ANNA);
        emails.putAndCommit(annaId);

        List<Integer> triedAt = Stream.of(0, 1, 5, 6, 35, 36, 155, 156, 515, 516, 10_000)
                .filter(this::triesAfterMinutes)
                .toList();

        assertThat(triedAt).isEqualTo(TRIES_AT);
        assertThat(waiting()).singleElement().matches(OutgoingEmail::isGivenUp);
        assertThat(log.getAll()).contains("not tried again");
    }

    @Test
    void theLastTryStillCarriesTheEmail() {
        failUntilTheLastTry();
        assertThat(waiting()).singleElement().satisfies(email -> {
            assertThat(email.isGivenUp()).isFalse();
            assertThat(email.getBody()).isNotEmpty();
        });

        sendAfterMinutes(TRIES_AT.getLast());

        assertThat(server.takenAddresses()).containsExactly(ANNA);
        assertThat(waiting()).isEmpty();
    }

    /** As if the application stopped during the last try: nobody would come back to clean up. */
    @Test
    void theTextIsGoneAsSoonAsTheLastTryStarts() {
        failUntilTheLastTry();
        Long id = waiting().getFirst().getId();

        assertThat(outbox.take(id, ServiceTestConfig.NOW.plus(Duration.ofDays(1))))
                .hasValueSatisfying(letter -> assertThat(letter.text()).isNotEmpty());

        assertThat(waiting()).singleElement().satisfies(email -> {
            assertThat(email.isGivenUp()).isTrue();
            assertThat(email.getBody()).isEmpty();
        });
    }

    /** As if the application stopped while sending: the try counts, and the email waits. */
    @Test
    void anEmailTakenOutIsNotTakenAgainUntilItsWaitIsOver() {
        emails.putAndCommit(annaId);
        Long id = waiting().getFirst().getId();

        assertThat(outbox.take(id, ServiceTestConfig.NOW)).isPresent();
        assertThat(outbox.take(id, ServiceTestConfig.NOW)).isEmpty();

        sendAfterMinutes(1);
        assertThat(server.takenAddresses()).containsExactly(ANNA);
    }

    /** An old hour that waits for its next try must never arrive after the new one. */
    @Test
    void aNewerEmailTakesThePlaceOfTheOneStillWaiting() {
        emails.putAndCommit(nikosId);
        server.refuse(ANNA);
        emails.putAndCommit(annaId);
        sendAfterMinutes(0);

        emails.putAndCommit(annaId, "Πέμπτη 18:00");

        assertThat(waiting()).extracting(OutgoingEmail::getBody).containsExactly("Πέμπτη 18:00");
        assertThat(server.takenAddresses()).containsExactly(NIKOS);
    }

    /** Such as when the forms sent all their emails of the day: the others leave as usual. */
    @Test
    void anEmailThatMustWaitLeavesOnItsDayAndHoldsUpNoOther() {
        emails.putAndCommitUntil(annaId, ServiceTestConfig.NOW.plus(Duration.ofMinutes(60)));
        emails.putAndCommit(nikosId);

        sendAfterMinutes(0);
        sendAfterMinutes(59);
        assertThat(server.takenAddresses()).containsExactly(NIKOS);

        sendAfterMinutes(60);
        assertThat(server.takenAddresses()).containsExactly(NIKOS, ANNA);
    }

    /** The old address may be a stranger's. */
    @Test
    void anotherAddressStopsTheEmailsToTheOldOne() {
        emails.putAndCommit(annaId);
        emails.putAndCommit(nikosId);
        StudentInput anna = students.details(teacherId, annaId);

        students.update(teacherId, annaId, new StudentInput(anna.fullName(),
                "new-" + ANNA, anna.grade(), anna.regionId(), anna.enrollments(),
                anna.preferences(), anna.makeup()));

        assertThat(waiting()).extracting(OutgoingEmail::getRecipient).containsExactly(NIKOS);
    }

    @Test
    void erasingAStudentStopsTheirEmails() {
        emails.putAndCommit(annaId);
        Long id = waiting().getFirst().getId();
        assertThat(outbox.take(id, ServiceTestConfig.NOW)).isPresent();

        students.delete(teacherId, annaId);

        assertThat(waiting()).isEmpty();
        // The email that was on its way: whatever became of it, there is nothing to note.
        outbox.sent(id);
        assertThat(outbox.isWaiting(id)).isFalse();
        assertThat(outbox.take(id, ServiceTestConfig.NOW)).isEmpty();
    }
}
