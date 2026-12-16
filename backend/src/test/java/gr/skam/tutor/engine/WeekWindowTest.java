package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WeekWindowTest {

    private static WeekWindow window(DayOfWeek day, String start, String end) {
        return new WeekWindow(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    @Test
    void slotsCountQuarterHoursFromMondayMidnight() {
        WeekWindow mondayMorning = window(DayOfWeek.MONDAY, "00:00", "00:15");
        WeekWindow tuesdayEvening = window(DayOfWeek.TUESDAY, "16:00", "17:30");

        assertThat(mondayMorning.startSlot()).isZero();
        assertThat(mondayMorning.endSlot()).isEqualTo(1);
        // One day is 96 slots; 16:00 is 64 slots into the day; 90 minutes are 6 slots.
        assertThat(tuesdayEvening.startSlot()).isEqualTo(96 + 64);
        assertThat(tuesdayEvening.endSlot()).isEqualTo(96 + 64 + 6);
    }

    @Test
    void aSlotTurnsBackIntoItsDayAndTime() {
        int sundayLate = window(DayOfWeek.SUNDAY, "23:30", "23:45").startSlot();

        assertThat(WeekWindow.dayOf(sundayLate)).isEqualTo(DayOfWeek.SUNDAY);
        assertThat(WeekWindow.timeOf(sundayLate)).isEqualTo(LocalTime.of(23, 30));
    }

    @Test
    void theEndMustComeAfterTheStart() {
        assertThatThrownBy(() -> window(DayOfWeek.FRIDAY, "19:00", "17:00"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> window(DayOfWeek.FRIDAY, "22:00", "00:00"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void timesMustBeOnAQuarterHour() {
        assertThatThrownBy(() -> window(DayOfWeek.FRIDAY, "17:10", "18:00"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> window(DayOfWeek.FRIDAY, "17:00", "18:00:30"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingPartsAreProgrammingErrors() {
        assertThatThrownBy(() -> new WeekWindow(null, LocalTime.NOON, LocalTime.of(13, 0)))
                .isInstanceOf(NullPointerException.class);
    }
}
