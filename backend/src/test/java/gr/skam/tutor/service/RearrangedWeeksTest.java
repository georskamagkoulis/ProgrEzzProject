package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import gr.skam.tutor.dto.LessonChange;
import gr.skam.tutor.dto.LessonTime;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.engine.LessonMove;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Rearrangement;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.engine.WeekScore;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.service.ActiveWeekReader.ActiveLesson;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RearrangedWeeksTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 9, 7);
    private static final LocalTime FOUR = LocalTime.of(16, 0);
    private static final LocalTime FIVE = LocalTime.of(17, 0);
    private static final LocalTime SIX = LocalTime.of(18, 0);

    private static PlacedLesson lesson(long subjectId, LocalTime start, LocalTime end,
            int rank) {
        return new PlacedLesson(subjectId, new WeekWindow(DayOfWeek.TUESDAY, start, end), 1, 5,
                List.of(new Seat(1, rank)));
    }

    private static TimetableLesson shown(long id, String subject, LocalTime start,
            LocalTime end, int rank) {
        return new TimetableLesson(id, DayOfWeek.TUESDAY, start, end, subject, "Άννα",
                "Γαλάτσι", List.of(new TimetableSeat(1L, "Άννα", rank)));
    }

    /**
     * Άννα hosts two lessons. The first (id 71) goes without a make-up and the second (id 72)
     * takes its time: the lesson now at 16:00 is 72, not 71, with its rank there.
     */
    @Test
    void aLessonThatTakesTheTimeOfAnotherAtTheSameHomeKeepsItsOwnId() {
        PlacedLesson cancelled = lesson(10, FOUR, FIVE, 1);
        PlacedLesson second = lesson(11, FIVE, SIX, 2);
        Rearrangement week = new Rearrangement(List.of(lesson(11, FOUR, FIVE, 1)), List.of(),
                List.of(new LessonMove(second, cancelled.time())), List.of(),
                new WeekScore(0, 0, 1, 0), true);

        RearrangedWeek shown = RearrangedWeeks.of(MONDAY, week,
                List.of(new ActiveLesson(71L, cancelled), new ActiveLesson(72L, second)),
                new NameBook(Map.of(1L, "Άννα"), Map.of(10L, "Αρχαία", 11L, "Λατινικά"),
                        Map.of(5L, "Γαλάτσι")));

        assertThat(shown).isEqualTo(new RearrangedWeek(MONDAY,
                List.of(new LessonTime(71L, DayOfWeek.TUESDAY, FOUR, FIVE),
                        new LessonTime(72L, DayOfWeek.TUESDAY, FIVE, SIX)),
                List.of(shown(72, "Λατινικά", FOUR, FIVE, 1)), List.of(),
                List.of(new LessonChange(shown(72, "Λατινικά", FIVE, SIX, 2),
                        DayOfWeek.TUESDAY, FOUR, FIVE)),
                List.of(), true));
    }
}
