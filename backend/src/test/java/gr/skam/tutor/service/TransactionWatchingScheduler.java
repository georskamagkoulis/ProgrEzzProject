package gr.skam.tutor.service;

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
    private volatile boolean transactionSeen;

    @Override
    public Schedule schedule(ScheduleProblem problem) {
        transactionSeen = TransactionSynchronizationManager.isActualTransactionActive();
        return engine.schedule(problem);
    }

    /** Whether a transaction was open during the last call. */
    boolean sawTransaction() {
        return transactionSeen;
    }
}
