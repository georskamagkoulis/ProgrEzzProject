package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.exception.ProblemCode;

/** Places the weekly times of a timetable on the calendar. */
final class WeekDates {

    /** The field the problems of a week as a whole are reported on. */
    static final String WEEK_START = "weekStart";

    private WeekDates() {
        // Static helper only.
    }

    /** The Monday of the week a date is in. */
    static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** The date and time a weekly time begins in the week of this Monday. */
    static LocalDateTime startOf(LocalDate weekStart, WeekWindow time) {
        return weekStart.plusDays(time.day().getValue() - DayOfWeek.MONDAY.getValue())
                .atTime(time.start());
    }

    /** Records INVALID for a week that does not start on a Monday; a missing one passes. */
    static void checkMonday(Problems problems, LocalDate weekStart) {
        if (weekStart != null && weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            problems.add(WEEK_START, ProblemCode.INVALID);
        }
    }

    /** Fails at once for a week that does not start on a Monday; a missing one passes. */
    static void requireMonday(LocalDate weekStart) {
        Problems problems = new Problems();
        checkMonday(problems, weekStart);
        problems.throwIfAny();
    }
}
