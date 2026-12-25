package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.entity.EmailTopic;
import gr.skam.tutor.entity.OutgoingEmail;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.repository.OutgoingEmailRepository;
import gr.skam.tutor.repository.ToldHoursRepository;
import gr.skam.tutor.repository.ToldWeekRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The emails to students that have not left yet. A change puts its email here in its own
 * transaction, so both are saved or neither; {@link OutboxSender} sends it afterwards.
 *
 * <p>An email leaves at least once, not exactly once: if the application stops after the mail
 * server took it and before it is deleted here, it is sent again. Rather twice than never.
 *
 * <p>Codes for signing in do not come here: they are useless after ten minutes, and the teacher
 * asks for another.
 */
@Component
@Transactional
class Outbox {

    /** Enough for every student of a few teachers; the rest leave in the next round. */
    private static final Limit PER_ROUND = Limit.of(100);

    private final OutgoingEmailRepository emails;
    private final ToldHoursRepository toldHours;
    private final ToldWeekRepository toldWeeks;
    private final Clock clock;

    Outbox(OutgoingEmailRepository emails, ToldHoursRepository toldHours,
            ToldWeekRepository toldWeeks, Clock clock) {
        this.emails = emails;
        this.toldHours = toldHours;
        this.toldWeeks = toldWeeks;
        this.clock = clock;
    }

    /**
     * Adds an email to a student, at the address they have now, in place of any on the same topic
     * still waiting: an old hour that leaves late must never arrive after the new one. Runs in
     * the caller's transaction, and fails at once without one.
     *
     * @param student the student, already saved
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void put(Student student, EmailTopic topic, String subject, String text) {
        put(student, topic, subject, text, Instant.now(clock));
    }

    /**
     * The same, for an email that must wait.
     *
     * @param leavesAt it does not leave before this moment
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void put(Student student, EmailTopic topic, String subject, String text, Instant leavesAt) {
        emails.deleteAbout(student.getId(), topic);
        OutgoingEmail email = new OutgoingEmail(student, topic, subject, text,
                Instant.now(clock));
        email.waitUntil(leavesAt);
        emails.save(email);
    }

    /** Forgets what waits for a student about a topic, as it is no longer true. */
    @Transactional(propagation = Propagation.MANDATORY)
    void forget(Student student, EmailTopic topic) {
        emails.deleteAbout(student.getId(), topic);
    }

    /**
     * Forgets what waits for a student's earlier addresses, which may be a stranger's. Lessons told
     * there no longer count as told: their email may be one of those deleted here.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void keepOnlyThoseTo(Student student) {
        emails.deleteToOtherAddresses(student.getId(), student.getEmail());
        toldHours.forgetOtherAddress(student.getId(), student.getEmail());
        toldWeeks.forgetOtherAddress(student.getId(), student.getEmail());
    }

    /** Finds the emails to send now, longest waiting first. */
    @Transactional(readOnly = true)
    List<Long> due(Instant now) {
        return emails.findDue(now, PER_ROUND);
    }

    /**
     * Takes an email out for one try, which counts from this moment.
     *
     * @return the email; empty if it left meanwhile, another sender has it, or its student was
     *         erased
     */
    Optional<Letter> take(Long id, Instant now) {
        return emails.lockById(id).flatMap(email -> {
            // Before the try starts: the last one empties the text.
            Letter letter = new Letter(email.getRecipient(), email.getSubject(), email.getBody());
            return email.startTry(now) ? Optional.of(letter) : Optional.empty();
        });
    }

    /** Forgets an email that the mail server took. */
    void sent(Long id) {
        emails.deleteIfThere(id);
    }

    /** Tells whether an email will be tried again: not given up, and its student still here. */
    @Transactional(readOnly = true)
    boolean isWaiting(Long id) {
        return emails.existsByIdAndGivenUpFalse(id);
    }
}
