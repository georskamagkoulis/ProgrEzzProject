package gr.skam.tutor.service;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.engine.CpSatScheduler;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.engine.Scheduler;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The real engine, noting whether a transaction was open when it was called. The tests' only
 * scheduler bean, so the service under test is the real, proxied one.
 */
class TransactionWatchingScheduler implements Scheduler {

    private final Scheduler engine = new CpSatScheduler();
    // Called from the test thread only.
    private boolean transactionSeen;

    @Override
    public Schedule schedule(ScheduleProblem problem) {
        transactionSeen |= TransactionSynchronizationManager.isActualTransactionActive();
        return engine.schedule(problem);
    }

    @Override
    public Optional<Schedule> alternative(ScheduleProblem problem, List<Schedule> earlier) {
        transactionSeen |= TransactionSynchronizationManager.isActualTransactionActive();
        return engine.alternative(problem, earlier);
    }

    /** Starts watching afresh: the bean is shared by every test of the context. */
    void forget() {
        transactionSeen = false;
    }

    /** Whether a transaction was open during any call since {@link #forget}. */
    boolean sawTransaction() {
        return transactionSeen;
    }
}
