package gr.skam.tutor.service;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import gr.skam.tutor.engine.Rearrangement;
import gr.skam.tutor.engine.Rearranger;
import gr.skam.tutor.engine.WeekChange;
import gr.skam.tutor.exception.SolverBusyException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Lets only a few weeks be worked out at the same time. The solver runs on the thread of the
 * request, and its own limits bound one run, not how many run together: without turns, one
 * teacher's app asking again and again could keep every thread and processor busy, and nobody
 * could sign in or open the student form.
 *
 * <p>Each teacher has one request at a time, and a second one is refused at once. So at most one
 * thread per teacher ever waits here, for a short while.
 */
@Component
class RearrangerTurns {

    /** Usually a week takes under a second, so the next try finds the solver free. */
    private static final Duration RETRY_AFTER = Duration.ofSeconds(5);

    private final Rearranger rearranger;
    private final Duration longestWait;
    private final Semaphore turns;
    private final Set<Long> teachersInside = ConcurrentHashMap.newKeySet();

    RearrangerTurns(Rearranger rearranger,
            @Value("${tutor.rearrangements.at-once:2}") int atOnce,
            @Value("${tutor.rearrangements.longest-wait:10s}") Duration longestWait) {
        if (atOnce < 1) {
            throw new IllegalArgumentException(
                    "tutor.rearrangements.at-once must be at least 1");
        }
        this.rearranger = rearranger;
        this.longestWait = longestWait;
        // Fair: whoever came first goes first.
        this.turns = new Semaphore(atOnce, true);
    }

    /**
     * Works out the week as {@link Rearranger#rearrange} does, once it is the teacher's turn.
     *
     * @throws SolverBusyException if the teacher already has a request here, or no turn came
     */
    Rearrangement rearrange(Long teacherId, WeekChange change) {
        if (!teachersInside.add(teacherId)) {
            throw new SolverBusyException(teacherId, RETRY_AFTER);
        }
        try {
            return inTurn(teacherId, change);
        } finally {
            teachersInside.remove(teacherId);
        }
    }

    private Rearrangement inTurn(Long teacherId, WeekChange change) {
        if (!turnCame()) {
            throw new SolverBusyException(teacherId, RETRY_AFTER);
        }
        try {
            return rearranger.rearrange(change);
        } finally {
            turns.release();
        }
    }

    private boolean turnCame() {
        try {
            return turns.tryAcquire(longestWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException stopped) {
            // The server is shutting down: refuse, and let the thread know.
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
