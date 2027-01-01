package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * The services on top of a @DataJpaTest slice, with a fixed clock. Every service test uses
 * this same configuration, so Spring builds the context once and reuses it.
 */
@TestConfiguration(proxyBeanMethods = false)
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
@Import({DefaultTeacherService.class, DefaultWeekService.class,
        DefaultLessonSetupService.class, DefaultTravelService.class,
        DefaultWishService.class, SavedWishes.class,
        DefaultRegionService.class, RegionRemoval.class, RegionUses.class, RegionFixtures.class,
        DefaultStudentService.class, StudentRegistration.class, StudentErasure.class,
        StudentChecks.class, DefaultStudentFormService.class, OpenForms.class, PublicUrl.class,
        PersonalLinkMail.class, EmailLimits.class, AnswerLimit.class,
        StudentFormReader.class, AnswerLinks.class, Secrets.class, DefaultFormLinkService.class,
        DefaultReadinessService.class, TravelGaps.class, SavedBuildReader.class,
        AdjustmentsLoader.class, ScheduleProblemLoader.class, ScheduleInputReader.class,
        BuildStamps.class,
        DefaultScheduleService.class,
        TimetableDrafts.class, SavedTimetableReader.class, TeacherNames.class,
        TodaysDataReader.class,
        DefaultTimetableService.class, DefaultAssistantService.class,
        MakeupHoursLoader.class, ActiveWeekReader.class, RearrangerTurns.class,
        DefaultRearrangementService.class,
        WeekLessonsReader.class, WeekChangeStore.class, DefaultTeachingWeekService.class,
        DefaultHoursNewsService.class, HoursNewsReader.class, HoursMail.class,
        DefaultWeekNewsService.class, WeekNewsReader.class, WeekMail.class,
        DefaultUnsentEmails.class, EmailCleanup.class,
        Outbox.class, OutboxFixtures.class,
        StudentFixtures.class, AdjustmentFixtures.class, ActiveTimetableFixtures.class,
        LaterRearrangements.class, LaterTeachingWeeks.class})
class ServiceTestConfig {

    static final Instant NOW = Instant.parse("2026-09-07T08:00:00Z");

    @Bean
    Clock clock() {
        return Clock.fixed(NOW, ZoneId.of("Europe/Athens"));
    }

    /** Fast hashing; these tests make only links, which are hashed without it. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(4);
    }

    /** The real engine, fast on the small data of these tests, watching for transactions. */
    @Bean
    TransactionWatchingScheduler scheduler() {
        return new TransactionWatchingScheduler();
    }

    /** The real engine again, keeping what it was asked. */
    @Bean
    WatchingRearranger rearranger() {
        return new WatchingRearranger();
    }

    /** Runs the call, which must fail with invalid data, and returns the problems found. */
    static List<DataProblem> problemsOf(ThrowingCallable call) {
        InvalidScheduleDataException thrown =
                catchThrowableOfType(InvalidScheduleDataException.class, call);
        if (thrown == null) {
            throw new AssertionError("Expected InvalidScheduleDataException, nothing was thrown");
        }
        return thrown.getProblems();
    }
}
