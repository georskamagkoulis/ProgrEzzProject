package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.stream.Stream;

import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.exception.TooManyEmailsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Limits the emails with a personal link. Anyone with a teacher's form can make it write to any
 * address: without limits they could flood a stranger, or use up what the mail service sends in
 * a day, and with it the teachers' sign-in codes.
 *
 * <p>Counts in memory only, so that nobody's emails are recorded: a restart forgets them, and a
 * second server would count its own. An email counts when it is written, even if its
 * transaction then fails. The counts are this singleton's only mutable state, guarded by its
 * lock, as teachers' requests run at the same time.
 */
@Component
class EmailLimits {

    /** Enough for a student who fills in the form again after losing the first email. */
    static final int FORM_TO_STUDENT = 3;

    /** From the forms of all teachers; a parent may write two or three children. */
    static final int FORM_TO_PERSON = 5;

    /** More than {@link StudentLimit#MAX_STUDENTS}: a whole class may answer in one evening. */
    static final int FROM_FORM = 150;

    /** Because the teacher asked for it. */
    static final int TEACHER_TO_STUDENT = 3;

    /** All the students of a teacher, once. */
    static final int FROM_TEACHER = 100;

    private static final Duration DAY = Duration.ofHours(24);
    private static final Logger LOG = LoggerFactory.getLogger(EmailLimits.class);

    private final PeriodCounts<Recipient> formToStudent = new PeriodCounts<>(FORM_TO_STUDENT, DAY);
    private final PeriodCounts<String> formToPerson = new PeriodCounts<>(FORM_TO_PERSON, DAY);
    private final PeriodCounts<Long> fromForm = new PeriodCounts<>(FROM_FORM, DAY);
    private final PeriodCounts<Recipient> teacherToStudent =
            new PeriodCounts<>(TEACHER_TO_STUDENT, DAY);
    private final PeriodCounts<Long> fromTeacher = new PeriodCounts<>(FROM_TEACHER, DAY);
    private final DailySlots fromAllForms;
    private final Object lock = new Object();
    private final Clock clock;

    EmailLimits(@Value("${tutor.emails.from-forms-a-day}") int fromFormsADay, Clock clock) {
        if (fromFormsADay < 1) {
            throw new IllegalArgumentException(
                    "tutor.emails.from-forms-a-day must be at least 1");
        }
        this.fromAllForms = new DailySlots(fromFormsADay);
        this.clock = clock;
    }

    /**
     * A student at one address: once the teacher corrects a wrong one, the emails that went
     * there must not stop the first to the right one.
     */
    private record Recipient(Long studentId, String address) {
    }

    /**
     * Counts one more email because of a form, if it may be sent.
     *
     * @param teacherId whose form it is
     * @param studentId who gets it
     * @param address where it goes
     * @param mayWait whether it is worth sending on a later day. Not for a student who has a
     *                link already: it would stop working today, and the new one come tomorrow
     * @return when it may leave: now, or a later day if all forms together sent too many; empty
     *         if the student, the person or the form had all those of the day, or it may not
     *         wait and would have to; then nothing is counted
     */
    Optional<Instant> countFromForm(Long teacherId, Long studentId, String address,
            boolean mayWait) {
        String person = Emails.person(address);
        Recipient recipient = new Recipient(studentId, address);
        synchronized (lock) {
            Instant now = clock.instant();
            if (fromForm.waitFor(teacherId, now).isPresent()) {
                LOG.warn("The form of teacher {} sent all its emails of the day", teacherId);
                return Optional.empty();
            }
            if (formToStudent.waitFor(recipient, now).isPresent()
                    || formToPerson.waitFor(person, now).isPresent()
                    || !mayWait && !fromAllForms.hasRoom(now)) {
                return Optional.empty();
            }
            formToStudent.add(recipient, now);
            formToPerson.add(person, now);
            fromForm.add(teacherId, now);
            Instant leavesAt = fromAllForms.take(now);
            if (leavesAt.isAfter(now)) {
                LOG.warn("All forms sent their emails of the day; one waits until {}", leavesAt);
            }
            return Optional.of(leavesAt);
        }
    }

    /**
     * Counts one more email that a teacher asked for.
     *
     * @param teacherId the teacher
     * @param studentId who gets it
     * @param address where it goes
     * @throws TooManyEmailsException if the student at this address, or the teacher, had all
     *         those of the day
     */
    void countFromTeacher(Long teacherId, Long studentId, String address) {
        Recipient recipient = new Recipient(studentId, address);
        synchronized (lock) {
            Instant now = clock.instant();
            Optional<Duration> wait = Stream.of(teacherToStudent.waitFor(recipient, now),
                            fromTeacher.waitFor(teacherId, now))
                    .flatMap(Optional::stream)
                    .max(Duration::compareTo);
            if (wait.isPresent()) {
                throw new TooManyEmailsException(teacherId, wait.get());
            }
            teacherToStudent.add(recipient, now);
            fromTeacher.add(teacherId, now);
        }
    }
}
