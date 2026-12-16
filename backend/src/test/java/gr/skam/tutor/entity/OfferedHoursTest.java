package gr.skam.tutor.entity;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OfferedHoursTest {

    private static WeeklyInterval at(DayOfWeek day, String start, String end) {
        return new WeeklyInterval(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    @Test
    void blockedHoursSplitAWorkingWindow() {
        List<WeeklyInterval> offered = OfferedHours.compute(
                List.of(at(DayOfWeek.MONDAY, "09:00", "14:00")),
                List.of(at(DayOfWeek.MONDAY, "11:00", "12:00")));

        assertThat(offered).containsExactly(
                at(DayOfWeek.MONDAY, "09:00", "11:00"),
                at(DayOfWeek.MONDAY, "12:00", "14:00"));
    }

    @Test
    void blockedHoursCoveringTheWholeWindowLeaveNothing() {
        List<WeeklyInterval> offered = OfferedHours.compute(
                List.of(at(DayOfWeek.MONDAY, "17:00", "19:00")),
                List.of(at(DayOfWeek.MONDAY, "16:00", "20:00")));

        assertThat(offered).isEmpty();
    }

    @Test
    void touchingAndOverlappingWorkingWindowsMerge() {
        List<WeeklyInterval> offered = OfferedHours.compute(
                List.of(at(DayOfWeek.TUESDAY, "17:00", "18:00"),
                        at(DayOfWeek.TUESDAY, "18:00", "19:00"),
                        at(DayOfWeek.TUESDAY, "18:30", "20:00")),
                List.of());

        assertThat(offered).containsExactly(at(DayOfWeek.TUESDAY, "17:00", "20:00"));
    }

    @Test
    void blockedHoursOnAnotherDayChangeNothing() {
        List<WeeklyInterval> offered = OfferedHours.compute(
                List.of(at(DayOfWeek.TUESDAY, "17:00", "20:00")),
                List.of(at(DayOfWeek.WEDNESDAY, "17:00", "20:00")));

        assertThat(offered).containsExactly(at(DayOfWeek.TUESDAY, "17:00", "20:00"));
    }

    @Test
    void resultComesInWeekOrder() {
        List<WeeklyInterval> offered = OfferedHours.compute(
                List.of(at(DayOfWeek.FRIDAY, "10:00", "12:00"),
                        at(DayOfWeek.MONDAY, "18:00", "20:00"),
                        at(DayOfWeek.MONDAY, "09:00", "11:00")),
                List.of());

        assertThat(offered).containsExactly(
                at(DayOfWeek.MONDAY, "09:00", "11:00"),
                at(DayOfWeek.MONDAY, "18:00", "20:00"),
                at(DayOfWeek.FRIDAY, "10:00", "12:00"));
    }

    @Test
    void handlesTheFirstAndLastQuarterOfTheDay() {
        List<WeeklyInterval> offered = OfferedHours.compute(
                List.of(at(DayOfWeek.SUNDAY, "00:00", "23:45")), List.of());

        assertThat(offered).containsExactly(at(DayOfWeek.SUNDAY, "00:00", "23:45"));
    }

    @Test
    void coversOnlyWindowsInsideOneOfferedInterval() {
        List<WeeklyInterval> offered = List.of(
                at(DayOfWeek.MONDAY, "09:00", "11:00"), at(DayOfWeek.MONDAY, "12:00", "14:00"));

        assertThat(OfferedHours.covers(offered, at(DayOfWeek.MONDAY, "12:00", "13:00"))).isTrue();
        assertThat(OfferedHours.covers(offered, at(DayOfWeek.MONDAY, "10:00", "13:00")))
                .isFalse();
    }
}
