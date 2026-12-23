package gr.skam.tutor.service;

import java.time.LocalDate;
import java.util.List;

import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ActiveTimetableFixtures.withMakeUp;
import static gr.skam.tutor.service.SeenWeeks.seen;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Until when a week can be undone: Άννα's lesson of Tuesday 16:00 is made up on Thursday, so
 * the first moment that matters is Tuesday 16:00.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class WeekUndoTest {

    private static final LocalDate THIS_WEEK = LocalDate.of(2026, 9, 7);

    private final RearrangementService rearrangements;
    private final LaterTeachingWeeks later;
    private final ActiveTimetableFixtures timetables;

    private Active active;

    WeekUndoTest(RearrangementService rearrangements, LaterTeachingWeeks later,
            ActiveTimetableFixtures timetables) {
        this.rearrangements = rearrangements;
        this.later = later;
        this.timetables = timetables;
    }

    @BeforeEach
    void confirmAWeek() {
        active = timetables.activate("week-undo@example.gr");
        CancellationsInput input = new CancellationsInput(THIS_WEEK,
                List.of(withMakeUp(active.lessonOfAnna())));
        rearrangements.confirm(active.teacherId(), input,
                seen(rearrangements.rearrange(active.teacherId(), input)));
    }

    @Test
    void aWeekCannotBeUndoneOnceAChangedLessonWasDue() {
        TeachingWeekService atFour = later.at(Tuesday.at(16, 0));

        assertThat(ServiceTestConfig.problemsOf(() -> atFour.undo(active.teacherId(), THIS_WEEK)))
                .containsExactly(new DataProblem("weekStart", ProblemCode.ALREADY_BEGUN));
        assertThat(atFour.week(active.teacherId(), THIS_WEEK).makeUps()).hasSize(1);
        assertThat(atFour.week(active.teacherId(), THIS_WEEK).canUndo()).isFalse();
    }

    @Test
    void aWeekCanBeUndoneUntilTheMinuteBefore() {
        TeachingWeekService beforeFour = later.at(Tuesday.at(15, 59));

        assertThat(beforeFour.week(active.teacherId(), THIS_WEEK).canUndo()).isTrue();
        beforeFour.undo(active.teacherId(), THIS_WEEK);

        assertThat(beforeFour.week(active.teacherId(), THIS_WEEK).makeUps()).isEmpty();
        assertThat(beforeFour.week(active.teacherId(), THIS_WEEK).canUndo()).isFalse();
    }

    @Test
    void undoingLeavesTheWeekOfAnotherTeacher() {
        Active other = timetables.activate("week-undo-other@example.gr");
        TeachingWeekService weeks = later.at(Tuesday.at(12, 0));

        weeks.undo(other.teacherId(), THIS_WEEK);

        assertThat(weeks.week(active.teacherId(), THIS_WEEK).makeUps()).hasSize(1);
    }

    @Test
    void aWeekStartsOnAMonday() {
        TeachingWeekService weeks = later.at(Tuesday.at(12, 0));
        LocalDate tuesday = THIS_WEEK.plusDays(1);

        assertThat(ServiceTestConfig.problemsOf(() -> weeks.undo(active.teacherId(), tuesday)))
                .containsExactly(new DataProblem("weekStart", ProblemCode.INVALID));
        assertThat(ServiceTestConfig.problemsOf(() -> weeks.week(active.teacherId(), tuesday)))
                .containsExactly(new DataProblem("weekStart", ProblemCode.INVALID));
    }
}
