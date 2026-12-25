package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import gr.skam.tutor.entity.OutgoingEmail;
import gr.skam.tutor.entity.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

/** Personal links by email when all the forms together may send one email a day. */
@DataJpaTest
@Import(ServiceTestConfig.class)
class PersonalLinkMailTest {

    private static final Instant TOMORROW = ServiceTestConfig.NOW.plus(Duration.ofHours(24));
    private static final Pattern LINK = Pattern.compile("/answer#(\\S+)");

    private final AnswerLinks links;
    private final Outbox outbox;
    private final OutboxFixtures emails;
    private final StudentFormService forms;
    private final StudentFixtures fixtures;
    private final PersonalLinkMail mail;

    private Long teacherId;
    private Student anna;
    private Student nikos;

    PersonalLinkMailTest(AnswerLinks links, Outbox outbox, OutboxFixtures emails,
            StudentFormService forms, StudentFixtures fixtures) {
        this.links = links;
        this.outbox = outbox;
        this.emails = emails;
        this.forms = forms;
        this.fixtures = fixtures;
        Clock clock = Clock.fixed(ServiceTestConfig.NOW, ZoneOffset.UTC);
        PublicUrl site = new PublicUrl("https://example.gr", new MockEnvironment());
        this.mail = new PersonalLinkMail(links, outbox, site,
                new EmailLimits(1, clock), clock);
    }

    /** Άννα took the one email of the day. */
    @BeforeEach
    void sendTheEmailOfTheDay() {
        teacherId = fixtures.teacher("personal-link@example.gr");
        Long subjectId = fixtures.subject(teacherId, "Αρχαία");
        anna = emails.student(fixtures.studentTaking(teacherId, subjectId,
                "anna-link@example.gr"));
        nikos = emails.student(fixtures.studentTaking(teacherId, subjectId,
                "nikos-link@example.gr"));
        mail.welcome(teacherId, anna);
    }

    private OutgoingEmail emailTo(Student student) {
        return emails.waiting(List.of(student.getId())).getFirst();
    }

    private String linkTo(Student student) {
        Matcher link = LINK.matcher(emailTo(student).getBody());
        assertThat(link.find()).isTrue();
        return link.group(1);
    }

    /** Or anyone with the form could leave a student without any link until tomorrow. */
    @Test
    void whoeverHasALinkKeepsItAndItsEmailStillLeavesNow() {
        String link = linkTo(anna);

        mail.alreadyAnswered(teacherId, anna);

        assertThat(linkTo(anna)).isEqualTo(link);
        assertThat(links.find(link).student()).isEqualTo(anna);
        assertThat(outbox.due(ServiceTestConfig.NOW)).containsExactly(emailTo(anna).getId());
    }

    @Test
    void aStudentWithoutALinkGetsItTomorrow() {
        mail.welcome(teacherId, nikos);

        Long email = emailTo(nikos).getId();
        assertThat(outbox.due(TOMORROW.minusSeconds(1))).doesNotContain(email);
        assertThat(outbox.due(TOMORROW)).contains(email);
    }

    @Test
    void whoeverAnswersAgainWhileWaitingIsNotPutOffFurther() {
        mail.welcome(teacherId, nikos);
        String link = linkTo(nikos);

        mail.alreadyAnswered(teacherId, nikos);

        assertThat(linkTo(nikos)).isEqualTo(link);
        assertThat(outbox.due(TOMORROW)).contains(emailTo(nikos).getId());
    }

    @Test
    void theTeachersEmailDoesNotWait() {
        mail.askedByTheTeacher(teacherId, nikos);

        assertThat(outbox.due(ServiceTestConfig.NOW)).contains(emailTo(nikos).getId());
    }

    /** Otherwise the student would get an email with a link that no longer works. */
    @Test
    void aLinkHandedOverStopsTheEmailWithTheOldOne() {
        String handedOver = forms.renewAnswerLink(teacherId, anna.getId()).token();

        assertThat(emails.waiting(List.of(anna.getId()))).isEmpty();
        assertThat(links.find(handedOver).student()).isEqualTo(anna);
    }
}
