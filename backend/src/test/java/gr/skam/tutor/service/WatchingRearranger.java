package gr.skam.tutor.service;

import gr.skam.tutor.engine.CpSatRearranger;
import gr.skam.tutor.engine.Rearrangement;
import gr.skam.tutor.engine.Rearranger;
import gr.skam.tutor.engine.WeekChange;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** The real engine, keeping the last change it was given and whether a transaction was open. */
class WatchingRearranger implements Rearranger {

    private final Rearranger engine = new CpSatRearranger();
    // Called from the test thread only.
    private WeekChange latest;
    private boolean transactionOpen;

    @Override
    public Rearrangement rearrange(WeekChange change) {
        latest = change;
        transactionOpen = TransactionSynchronizationManager.isActualTransactionActive();
        return engine.rearrange(change);
    }

    /** The change of the last call. */
    WeekChange lastChange() {
        return latest;
    }

    /** Whether a transaction was open during the last call. */
    boolean sawTransaction() {
        return transactionOpen;
    }
}
