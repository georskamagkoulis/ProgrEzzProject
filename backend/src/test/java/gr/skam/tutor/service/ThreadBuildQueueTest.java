package gr.skam.tutor.service;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Builds wait their turn, and one that throws does not stop the ones after it. */
class ThreadBuildQueueTest {

    private static final long WAIT_SECONDS = 10;

    private final ThreadBuildQueue queue = new ThreadBuildQueue(1);

    @AfterEach
    void stopThreads() {
        queue.stop();
    }

    @Test
    void theSecondBuildStartsOnlyWhenTheFirstEnds() throws InterruptedException {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch firstMayEnd = new CountDownLatch(1);
        CountDownLatch secondRan = new CountDownLatch(1);
        AtomicBoolean secondRanEarly = new AtomicBoolean();
        queue.enqueue(() -> {
            firstStarted.countDown();
            await(firstMayEnd);
        });
        queue.enqueue(() -> {
            secondRanEarly.set(firstMayEnd.getCount() > 0);
            secondRan.countDown();
        });

        assertThat(firstStarted.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
        firstMayEnd.countDown();

        assertThat(secondRan.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(secondRanEarly).isFalse();
    }

    @Test
    void aBuildThatThrowsLeavesTheQueueWorking() throws InterruptedException {
        CountDownLatch nextRan = new CountDownLatch(1);
        queue.enqueue(ThreadBuildQueueTest::broken);
        queue.enqueue(nextRan::countDown);

        assertThat(nextRan.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void atLeastOneBuildMustRun() {
        assertThatThrownBy(() -> new ThreadBuildQueue(0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static void broken() {
        throw new IllegalStateException("broken build");
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", interrupted);
        }
    }
}
