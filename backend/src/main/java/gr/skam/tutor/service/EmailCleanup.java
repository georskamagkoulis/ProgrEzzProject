package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import gr.skam.tutor.repository.OutgoingEmailRepository;
import gr.skam.tutor.repository.ToldHoursRepository;
import gr.skam.tutor.repository.ToldWeekRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes what nobody needs any more (GDPR): the emails given up, which still hold an address,
 * and what students were told of weeks long past.
 */
@Component
class EmailCleanup {

    /** Long enough for the teacher to see that an email did not leave. */
    static final Duration KEPT = Duration.ofDays(30);

    private final OutgoingEmailRepository emails;
    private final ToldHoursRepository toldHours;
    private final ToldWeekRepository toldWeeks;
    private final Clock clock;

    EmailCleanup(OutgoingEmailRepository emails, ToldHoursRepository toldHours,
            ToldWeekRepository toldWeeks, Clock clock) {
        this.emails = emails;
        this.toldHours = toldHours;
        this.toldWeeks = toldWeeks;
        this.clock = clock;
    }

    /**
     * One transaction: an email given up is what says that its student was not told. Without the
     * teachers' locks, which it would need all at once: if one of them sends again at that very
     * moment, the student may get the email twice, or this waits for the next day.
     */
    @Scheduled(initialDelayString = "${tutor.cleanup.first}",
            fixedDelayString = "${tutor.cleanup.every}")
    @Transactional
    void deleteOld() {
        Instant before = Instant.now(clock).minus(KEPT);
        toldHours.forgetGivenUp(before);
        toldWeeks.forgetGivenUp(before);
        emails.deleteGivenUp(before);
        toldWeeks.deleteBefore(LocalDate.now(clock).minusDays(KEPT.toDays()));
    }
}
