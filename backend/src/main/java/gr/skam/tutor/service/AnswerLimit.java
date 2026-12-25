package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;

import gr.skam.tutor.exception.FormBusyException;
import org.springframework.stereotype.Component;

/**
 * Limits how many answers a form takes in an hour. Anyone with the link can fill it in with
 * made-up students, and from many addresses the limits per address would not stop them. The
 * price: they can also use up the answers of the hour, until the teacher makes a new link.
 *
 * <p>Every accepted answer counts, also for an email that is a student's already: counting only
 * the new ones would show who has lessons with the teacher. The counts are kept by the secret
 * part of the link, so a new link starts from zero.
 *
 * <p>In memory only: a restart forgets the counts, and a second server would keep its own. An
 * answer counts even if its transaction then fails. The counts are this singleton's only
 * mutable state, guarded by its lock.
 */
@Component
class AnswerLimit {

    /** More than a class that fills in the form together, in one lesson. */
    static final int ANSWERS_AN_HOUR = 40;

    private final PeriodCounts<String> answers =
            new PeriodCounts<>(ANSWERS_AN_HOUR, Duration.ofHours(1));
    private final Object lock = new Object();
    private final Clock clock;

    AnswerLimit(Clock clock) {
        this.clock = clock;
    }

    /**
     * Fails if the form took all its answers of the hour. The caller holds the lock of the
     * teacher's row until the answer is counted, so that no other slips in between.
     *
     * @param formToken the secret part of the form's link
     * @param teacherId whose form it is, for the log
     * @throws FormBusyException if it did
     */
    void requireRoom(String formToken, Long teacherId) {
        synchronized (lock) {
            answers.waitFor(formToken, clock.instant()).ifPresent(wait -> {
                throw new FormBusyException(teacherId, wait);
            });
        }
    }

    /** Counts one more accepted answer. */
    void count(String formToken) {
        synchronized (lock) {
            answers.add(formToken, clock.instant());
        }
    }
}
