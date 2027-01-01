package gr.skam.tutor.devdata;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableGap;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.dto.WishesNotKept;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TimetableTextTest {

    @Test
    void writesTheSummaryEachLessonAndEachGap() {
        TimetableLesson pair = new TimetableLesson(1L, DayOfWeek.TUESDAY, LocalTime.of(17, 0),
                LocalTime.of(18, 30), "Αρχαία", "Άννα", "Γαλάτσι",
                List.of(new TimetableSeat(1L, "Άννα", 1), new TimetableSeat(2L, "Νίκος", 2)));
        TimetableGap gap = new TimetableGap(3L, "Ελένη", "Λατινικά", 1);

        Timetable timetable =
                new Timetable(1L, List.of(pair), List.of(gap), true, false, List.of(),
                WishesNotKept.NONE);

        assertThat(TimetableText.lines(timetable))
                .containsExactly(
                        "Timetable (proven best): lessons 1, subjects not fully placed 1",
                        "TUESDAY 17:00-18:30 Αρχαία, Γαλάτσι at Άννα: Άννα #1, Νίκος #2",
                        "Not placed: Ελένη, Λατινικά, 1 lesson(s) missing");
    }

    @Test
    void saysWhenTheTimetableIsOnlyTheBestFoundOrNeedsRebuilding() {
        Timetable broken = new Timetable(1L, List.of(), List.of(), false, true, List.of(),
                WishesNotKept.NONE);
        assertThat(TimetableText.lines(broken))
                .containsExactly("Timetable (best found, NEEDS REBUILD): lessons 0, "
                        + "subjects not fully placed 0");
    }
}
