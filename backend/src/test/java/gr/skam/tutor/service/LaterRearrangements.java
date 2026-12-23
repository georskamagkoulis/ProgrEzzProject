package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;

import jakarta.validation.Validator;
import org.springframework.boot.test.context.TestComponent;

/** The rearrangement service with another clock than the fixed one of the other beans. */
@TestComponent
class LaterRearrangements {

    private final ActiveWeekReader reader;
    private final WeekChangeStore store;
    private final Validator validator;

    LaterRearrangements(ActiveWeekReader reader, WeekChangeStore store, Validator validator) {
        this.reader = reader;
        this.store = store;
        this.validator = validator;
    }

    RearrangementService at(Clock clock) {
        return new DefaultRearrangementService(reader,
                new RearrangerTurns(new WatchingRearranger(), 1, Duration.ZERO), store,
                validator, clock);
    }
}
