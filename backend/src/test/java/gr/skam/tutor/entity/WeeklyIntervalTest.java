package gr.skam.tutor.entity;

import java.time.DayOfWeek;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WeeklyIntervalTest {

    private static WeeklyInterval tuesday(String start, String end) {
        return new WeeklyInterval(DayOfWeek.TUESDAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    @Test
    void intervalsThatOnlyTouchDoNotOverlap() {
        WeeklyInterval first = tuesday("17:00", "18:00");
        WeeklyInterval next = tuesday("18:00", "19:00");

        assertThat(first.overlaps(next)).isFalse();
        assertThat(next.overlaps(first)).isFalse();
    }

    @Test
    void intervalsSharingOneQuarterOverlap() {
        WeeklyInterval first = tuesday("17:00", "18:15");
        WeeklyInterval next = tuesday("18:00", "19:00");

        assertThat(first.overlaps(next)).isTrue();
    }

    @Test
    void sameHoursOnDifferentDaysDoNotOverlap() {
        WeeklyInterval tuesday = tuesday("17:00", "18:00");
        WeeklyInterval thursday = new WeeklyInterval(DayOfWeek.THURSDAY, LocalTime.of(17, 0),
                LocalTime.of(18, 0));

        assertThat(tuesday.overlaps(thursday)).isFalse();
    }

    @Test
    void containsIntervalInsideIt() {
        WeeklyInterval window = tuesday("16:00", "20:00");

        assertThat(window.contains(tuesday("17:00", "18:00"))).isTrue();
        assertThat(window.contains(window)).isTrue();
    }

    @Test
    void containsIntervalsSharingAnEdge() {
        WeeklyInterval window = tuesday("16:00", "20:00");

        assertThat(window.contains(tuesday("16:00", "17:00"))).isTrue();
        assertThat(window.contains(tuesday("19:00", "20:00"))).isTrue();
    }

    @Test
    void doesNotContainIntervalThatSpillsOverTheEnd() {
        WeeklyInterval window = tuesday("16:00", "20:00");

        assertThat(window.contains(tuesday("19:30", "20:30"))).isFalse();
    }

    @Test
    void doesNotContainIntervalThatStartsBefore() {
        WeeklyInterval window = tuesday("16:00", "20:00");

        assertThat(window.contains(tuesday("15:45", "17:00"))).isFalse();
    }

    @Test
    void doesNotContainSameHoursOnAnotherDay() {
        WeeklyInterval window = tuesday("16:00", "20:00");
        WeeklyInterval wednesday = new WeeklyInterval(DayOfWeek.WEDNESDAY, LocalTime.of(17, 0),
                LocalTime.of(18, 0));

        assertThat(window.contains(wednesday)).isFalse();
    }

    @Test
    void rejectsIntervalThatEndsBeforeItStarts() {
        assertThatThrownBy(() -> tuesday("19:00", "18:00"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsTimesOffTheQuarterHour() {
        assertThatThrownBy(() -> tuesday("17:10", "18:00"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tuesday("17:00", "17:50"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsTimesWithSeconds() {
        assertThatThrownBy(() -> tuesday("17:00:30", "18:00"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void measuresLengthInMinutes() {
        assertThat(tuesday("17:00", "18:30").longestLessonMinutes()).isEqualTo(90);
        assertThat(tuesday("17:15", "18:15").longestLessonMinutes()).isEqualTo(45);
        assertThat(tuesday("17:45", "18:00").longestLessonMinutes()).isZero();
    }

    @Test
    void rejectsIntervalThatEndsWhenItStarts() {
        assertThatThrownBy(() -> tuesday("18:00", "18:00"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
