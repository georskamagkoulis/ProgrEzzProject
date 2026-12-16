package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LearnerTest {

    private static final long ANCIENT_GREEK = 10L;

    private static WeekWindow tuesday(String start, String end) {
        return new WeekWindow(DayOfWeek.TUESDAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static Learner learner(GroupChoice grouping, WeekWindow... preferences) {
        return new Learner(1, "LYK_C", true, 1L,
                List.of(new Course(ANCIENT_GREEK, 1, grouping)), List.of(preferences));
    }

    @Test
    void theRankIsThatOfTheBestPreferenceHoldingTheWholeLesson() {
        // Second and third choices overlap at 18:00-19:00; the better of the two counts.
        Learner learner = learner(GroupChoice.EITHER, tuesday("16:00", "17:00"),
                tuesday("17:00", "19:00"), tuesday("18:00", "20:00"));
        WeekWindow sixToSeven = tuesday("18:00", "19:00");
        WeekWindow sevenToEight = tuesday("19:00", "20:00");

        assertThat(learner.rankOf(sixToSeven.startSlot(), sixToSeven.endSlot())).hasValue(2);
        assertThat(learner.rankOf(sevenToEight.startSlot(), sevenToEight.endSlot()))
                .hasValue(3);
    }

    @Test
    void touchingPreferencesDoNotJoinIntoOne() {
        Learner learner = learner(GroupChoice.EITHER, tuesday("17:00", "18:00"),
                tuesday("18:00", "19:00"));
        WeekWindow acrossBoth = tuesday("17:30", "18:30");

        assertThat(learner.rankOf(acrossBoth.startSlot(), acrossBoth.endSlot())).isEmpty();
    }

    @Test
    void onlyStudentsWhoDidNotAskToBeAloneMayJoinAGroup() {
        assertThat(learner(GroupChoice.ALONE).acceptsGroupIn(ANCIENT_GREEK)).isFalse();
        assertThat(learner(GroupChoice.GROUP).acceptsGroupIn(ANCIENT_GREEK)).isTrue();
        assertThat(learner(GroupChoice.EITHER).acceptsGroupIn(ANCIENT_GREEK)).isTrue();
        assertThat(learner(GroupChoice.EITHER).acceptsGroupIn(11L)).isFalse();
    }

    @Test
    void aStudentsCourseIsFoundBySubject() {
        Learner learner = learner(GroupChoice.EITHER);

        assertThat(learner.course(ANCIENT_GREEK))
                .contains(new Course(ANCIENT_GREEK, 1, GroupChoice.EITHER));
        assertThat(learner.course(11L)).isEmpty();
    }

    @Test
    void aStudentTakesEachSubjectOnceAndAtLeastOnceAWeek() {
        List<Course> twice = List.of(new Course(ANCIENT_GREEK, 1, GroupChoice.ALONE),
                new Course(ANCIENT_GREEK, 2, GroupChoice.GROUP));

        assertThatThrownBy(() -> new Learner(1, "LYK_C", true, 1L, twice, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Course(ANCIENT_GREEK, 0, GroupChoice.EITHER))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
