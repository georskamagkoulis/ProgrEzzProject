package gr.skam.tutor.service;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Clocks on Tuesday 8 September 2026, the day after the clock of {@link ServiceTestConfig}. */
final class Tuesday {

    private static final ZoneId ATHENS = ZoneId.of("Europe/Athens");

    private Tuesday() {
        // Static helper only.
    }

    static Clock at(int hour, int minute) {
        return Clock.fixed(ZonedDateTime.of(2026, 9, 8, hour, minute, 0, 0, ATHENS).toInstant(),
                ATHENS);
    }
}
