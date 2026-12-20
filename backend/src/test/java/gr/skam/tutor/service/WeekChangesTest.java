package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.WeekLessonChange;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What is saved for a week that was already changed once. Lesson 71 is usually at 16:00. */
class WeekChangesTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 9, 7);
    private static final PlacedLesson AT_FOUR = at(16);
    private static final PlacedLesson AT_FIVE = at(17);

    private static PlacedLesson at(int hour) {
        return new PlacedLesson(10, new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(hour, 0),
                LocalTime.of(hour + 1, 0)), 1, 5, List.of(new Seat(1, 1)));
    }

    /** The proposal in which lesson 71 is at this hour, after another lesson is cancelled. */
    private static RearrangedWeek proposalWithLessonAt(int hour) {
        return new RearrangedWeek(MONDAY, List.of(),
                List.of(new TimetableLesson(71L, DayOfWeek.TUESDAY, LocalTime.of(hour, 0),
                        LocalTime.of(hour + 1, 0), "Αρχαία", "Άννα", "Γαλάτσι", List.of())),
                List.of(), List.of(), List.of(), true);
    }

    private static List<WeekLessonChange> changesOf(WeekLesson before, RearrangedWeek after) {
        CancellationsInput other = new CancellationsInput(MONDAY,
                List.of(new CancellationInput(72L, false)));
        return WeekChanges.of(List.of(before), other, after);
    }

    @Test
    void aMovedLessonBackAtItsUsualTimeIsNoChange() {
        WeekLesson moved = new WeekLesson(71L, AT_FOUR, Optional.of(AT_FIVE), 0);

        assertThat(changesOf(moved, proposalWithLessonAt(16))).isEmpty();
    }

    @Test
    void anEarlierChangeThatStillHoldsIsSavedAgain() {
        WeekLesson madeUp = new WeekLesson(71L, AT_FOUR, Optional.of(AT_FIVE), 1);

        List<WeekLessonChange> changes = changesOf(madeUp, proposalWithLessonAt(17));

        assertThat(changes).extracting(WeekLessonChange::getCancellations).containsExactly(1);
        assertThat(changes.getFirst().getInterval()).isPresent();
    }
}
