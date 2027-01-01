package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.BuildStatus;
import gr.skam.tutor.dto.BuildStatus.Failure;
import gr.skam.tutor.dto.BuildStatus.Kind;
import gr.skam.tutor.dto.BuildStatus.State;
import gr.skam.tutor.dto.ReadinessReport;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.Trade;
import gr.skam.tutor.dto.WishesNotKept;
import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.engine.TooManyOptionsException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.exception.TimetablesChangedException;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The two steps of the button, with the engine, the database and the queue replaced: the
 * queue keeps the work until the test runs it, so every state can be seen.
 */
class DefaultTimetableBuildsTest {

    private static final Long MARIA = 1L;
    private static final Timetable BEST =
            new Timetable(7, List.of(), List.of(), true, false, List.of(), WishesNotKept.NONE);
    private static final Alternative OTHER = new Alternative(
            new Timetable(8, List.of(), List.of(), true, false, List.of(),
            WishesNotKept.NONE), new Trade(0, 0, 3, 0));
    private static final TimetableChoices BEST_ONLY =
            new TimetableChoices(BEST, List.of(), List.of(), false);
    private static final TimetableChoices WITH_OTHER =
            new TimetableChoices(BEST, List.of(OTHER), List.of(), false);

    private final FakeReadiness readiness = new FakeReadiness();
    private final FakeSchedules schedules = new FakeSchedules();
    private final List<Runnable> queued = new ArrayList<>();
    private final FakeDatabase database = new FakeDatabase();
    private final TimetableBuilds builds = new DefaultTimetableBuilds(readiness, schedules,
            new BuildBoard(), queued::add, database);

    @Test
    void aPressIsQueuedAndAnotherPressFindsTheSameWorkWithoutAskingAgain() {
        assertThat(builds.start(MARIA)).isEqualTo(status(Kind.BUILD, State.QUEUED, null, null));
        readiness.ready = false;

        assertThat(builds.start(MARIA)).isEqualTo(status(Kind.BUILD, State.QUEUED, null, null));
        assertThat(builds.startAnother(MARIA))
                .isEqualTo(status(Kind.BUILD, State.QUEUED, null, null));
        assertThat(queued).hasSize(1);
    }

    /** Until the build saves its best, the drafts in the database are an older build's. */
    @Test
    void theBestIsShownOnceSavedAndNotBefore() {
        database.saved = Optional.of(WITH_OTHER);
        List<BuildStatus> seenMeanwhile = new ArrayList<>();
        schedules.beforeBest = () -> seenMeanwhile.add(builds.latest(MARIA).orElseThrow());
        schedules.afterBest = () -> seenMeanwhile.add(builds.latest(MARIA).orElseThrow());
        builds.start(MARIA);

        runQueued();

        assertThat(seenMeanwhile).containsExactly(
                status(Kind.BUILD, State.RUNNING, null, null),
                status(Kind.BUILD, State.RUNNING, WITH_OTHER, null));
        assertThat(database.askedFor).containsOnly(Optional.of(BEST.id()));
        assertThat(builds.latest(MARIA))
                .contains(status(Kind.BUILD, State.DONE, WITH_OTHER, null));
    }

    @Test
    void oneMoreShowsTheBuildItAddsToAndSaysWhenNoneDiffers() {
        database.saved = Optional.of(WITH_OTHER);
        builds.startAnother(MARIA);
        runQueued();
        assertThat(builds.latest(MARIA))
                .contains(status(Kind.ANOTHER, State.DONE, WITH_OTHER, null));

        schedules.alternative = Optional.empty();
        builds.startAnother(MARIA);
        runQueued();
        assertThat(builds.latest(MARIA)).contains(
                new BuildStatus(Kind.ANOTHER, State.DONE, WITH_OTHER, true, null));
    }

    @Test
    void missingDataIsAnsweredAtOnceAndStartsNothing() {
        readiness.ready = false;

        assertThatThrownBy(() -> builds.start(MARIA))
                .isInstanceOf(ScheduleNotReadyException.class);
        assertThatThrownBy(() -> builds.startAnother(MARIA))
                .isInstanceOf(ScheduleNotReadyException.class);
        assertThat(queued).isEmpty();
        assertThat(builds.latest(MARIA)).isEmpty();
    }

    @Test
    void eachFailureTheTeacherCanActOnHasItsName() {
        assertThat(failureOf(new ScheduleNotReadyException(MARIA))).isEqualTo(Failure.NOT_READY);
        assertThat(failureOf(new NoScheduleFoundException("UNKNOWN")))
                .isEqualTo(Failure.NOTHING_FOUND);
        assertThat(failureOf(new TooManyOptionsException(100, 100_000)))
                .isEqualTo(Failure.TOO_MANY_OPTIONS);
        assertThat(failureOf(new TimetablesChangedException("new build")))
                .isEqualTo(Failure.CHANGED_MEANWHILE);
        assertThat(failureOf(new DataIntegrityViolationException("deleted")))
                .isEqualTo(Failure.CHANGED_MEANWHILE);
        assertThat(failureOf(new ResourceNotFoundException("no build")))
                .isEqualTo(Failure.NO_BUILD);
    }

    /** A change after the best was saved: the teacher still sees the best, and why it ended. */
    @Test
    void aFailureAfterTheBestKeepsShowingIt() {
        database.saved = Optional.of(BEST_ONLY);
        schedules.failureAfterBest = new TimetablesChangedException("a lock meanwhile");
        builds.start(MARIA);

        runQueued();

        assertThat(builds.latest(MARIA)).contains(
                status(Kind.BUILD, State.FAILED, BEST_ONLY, Failure.CHANGED_MEANWHILE));
    }

    /** Never "running" forever: the teacher sees an error and may press again. */
    @Test
    void anUnforeseenFailureEndsTheWorkAndGoesToTheQueuesLog() {
        schedules.failure = new IllegalStateException("bug");
        builds.start(MARIA);

        assertThatThrownBy(this::runQueued).isSameAs(schedules.failure);

        assertThat(builds.latest(MARIA))
                .contains(status(Kind.BUILD, State.FAILED, null, Failure.SERVER_ERROR));
        assertThat(builds.start(MARIA)).isEqualTo(status(Kind.BUILD, State.QUEUED, null, null));
    }

    @Test
    void workTheQueueRefusesDoesNotWaitForever() {
        TimetableBuilds stopping = new DefaultTimetableBuilds(readiness, schedules,
                new BuildBoard(), DefaultTimetableBuildsTest::refuse, database);

        assertThatThrownBy(() -> stopping.start(MARIA))
                .isInstanceOf(TaskRejectedException.class);

        assertThat(stopping.latest(MARIA))
                .contains(status(Kind.BUILD, State.FAILED, null, Failure.SERVER_ERROR));
    }

    private Failure failureOf(RuntimeException failure) {
        schedules.failure = failure;
        builds.start(MARIA);
        runQueued();
        return builds.latest(MARIA).orElseThrow().failure();
    }

    private void runQueued() {
        List<Runnable> work = List.copyOf(queued);
        queued.clear();
        work.forEach(Runnable::run);
    }

    private static void refuse(Runnable build) {
        throw new TaskRejectedException("shutting down, " + build + " not taken");
    }

    private static BuildStatus status(Kind kind, State state, TimetableChoices choices,
            Failure failure) {
        return new BuildStatus(kind, state, choices, false, failure);
    }

    private static final class FakeReadiness implements ReadinessService {

        private boolean ready = true;

        @Override
        public ReadinessReport check(Long teacherId) {
            return new ReadinessReport(!ready, false, false, false, List.of(), List.of());
        }

        @Override
        public ReadinessReport check(Long teacherId, Set<Long> studentIds) {
            return check(teacherId);
        }

        @Override
        public ReadinessReport checkActiveTimetable(Long teacherId) {
            return check(teacherId);
        }
    }

    /** The latest build in the database, and which best each read asked for. */
    private static final class FakeDatabase implements SavedBuilds {

        private Optional<TimetableChoices> saved = Optional.empty();
        private final List<Optional<Long>> askedFor = new ArrayList<>();

        @Override
        public Optional<TimetableChoices> latest(Long teacherId, Optional<Long> bestId,
                List<BuildProgress.SetAside> setAside) {
            askedFor.add(bestId);
            return saved;
        }
    }

    /** Hands over the best, then one alternative; or fails, as the test asks. */
    private static final class FakeSchedules implements ScheduleService {

        private RuntimeException failure;
        private RuntimeException failureAfterBest;
        private Runnable beforeBest = () -> {
            // Nothing to look at, unless the test asks.
        };
        private Runnable afterBest = beforeBest;
        private Optional<Alternative> alternative = Optional.of(OTHER);

        @Override
        public TimetableChoices generate(Long teacherId) {
            return generate(teacherId, part -> {
                // The whole build only.
            });
        }

        @Override
        public TimetableChoices generate(Long teacherId, Consumer<TimetableChoices> progress) {
            if (failure != null) {
                throw failure;
            }
            beforeBest.run();
            progress.accept(BEST_ONLY);
            if (failureAfterBest != null) {
                throw failureAfterBest;
            }
            afterBest.run();
            progress.accept(WITH_OTHER);
            return WITH_OTHER;
        }

        @Override
        public Optional<Alternative> another(Long teacherId) {
            return alternative;
        }
    }
}
