package gr.skam.tutor.service;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.engine.Rearrangement;
import gr.skam.tutor.engine.Rearranger;
import gr.skam.tutor.exception.SolverBusyException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Who gets a turn at the solver, with a stand-in that holds its turn until told to finish.
 * What is asked and answered does not matter here, so both are null.
 */
class RearrangerTurnsTest {

    private static final long MARIA = 1;
    private static final long NIKOS = 2;
    private static final Duration NO_WAIT = Duration.ZERO;
    private static final Duration LONG_WAIT = Duration.ofSeconds(30);

    private final CountDownLatch started = new CountDownLatch(1);
    private final CountDownLatch finish = new CountDownLatch(1);
    private final ExecutorService requests = Executors.newCachedThreadPool();

    private final Rearranger slow = change -> {
        started.countDown();
        await(finish);
        return null;
    };

    private final Rearranger findsNothing = change -> {
        throw new NoScheduleFoundException("INFEASIBLE");
    };

    @AfterEach
    void stop() {
        finish.countDown();
        requests.shutdownNow();
    }

    @Test
    void aSecondRequestOfTheSameTeacherIsRefusedAtOnce() {
        // A free turn and a long wait: only the rule per teacher can refuse.
        RearrangerTurns turns = new RearrangerTurns(slow, 2, LONG_WAIT);
        CompletableFuture<Rearrangement> first = ask(turns, MARIA);
        await(started);

        assertThatThrownBy(() -> turns.rearrange(MARIA, null))
                .isInstanceOf(SolverBusyException.class);

        finish.countDown();
        first.join();
        assertThat(turns.rearrange(MARIA, null)).isNull();
    }

    @Test
    void anotherTeacherIsRefusedWhenNoTurnComesInTime() {
        RearrangerTurns turns = new RearrangerTurns(slow, 1, NO_WAIT);
        CompletableFuture<Rearrangement> first = ask(turns, MARIA);
        await(started);

        assertThatThrownBy(() -> turns.rearrange(NIKOS, null))
                .isInstanceOf(SolverBusyException.class);

        finish.countDown();
        first.join();
        assertThat(turns.rearrange(NIKOS, null)).isNull();
    }

    @Test
    void anotherTeacherWaitsForTheTurn() {
        RearrangerTurns turns = new RearrangerTurns(slow, 1, LONG_WAIT);
        CompletableFuture<Rearrangement> first = ask(turns, MARIA);
        await(started);
        CompletableFuture<Rearrangement> second = ask(turns, NIKOS);
        // Without the wait it would be refused, now or once it starts.
        assertThat(second).isNotCompletedExceptionally();

        finish.countDown();

        assertThat(CompletableFuture.allOf(first, second)).succeedsWithin(LONG_WAIT);
    }

    @Test
    void aSettingThatLetsNobodyInStopsTheStart() {
        assertThatThrownBy(() -> new RearrangerTurns(slow, 0, NO_WAIT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aFailureGivesTheTurnBack() {
        RearrangerTurns turns = new RearrangerTurns(findsNothing, 1, NO_WAIT);

        assertThatThrownBy(() -> turns.rearrange(MARIA, null))
                .isInstanceOf(NoScheduleFoundException.class);
        // Not SolverBusyException, as if the first one were still inside.
        assertThatThrownBy(() -> turns.rearrange(MARIA, null))
                .isInstanceOf(NoScheduleFoundException.class);
    }

    private CompletableFuture<Rearrangement> ask(RearrangerTurns turns, long teacherId) {
        return CompletableFuture.supplyAsync(() -> turns.rearrange(teacherId, null), requests);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(LONG_WAIT.toSeconds(), TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(stopped);
        }
    }
}
