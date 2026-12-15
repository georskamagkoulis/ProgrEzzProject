package gr.skam.tutor.repository;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;

import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.WeeklyInterval;

/** Fixed test data, so no test depends on the real clock or on random values. */
final class Fixtures {

    static final Instant NOW = Instant.parse("2026-09-07T08:00:00Z");

    private Fixtures() {
    }

    static Teacher teacher(String email) {
        return new Teacher("Μαρία Παπαδοπούλου", email, NOW);
    }

    static WeeklyInterval interval(DayOfWeek day, String start, String end) {
        return new WeeklyInterval(day, LocalTime.parse(start), LocalTime.parse(end));
    }
}
