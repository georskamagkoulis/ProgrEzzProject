package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.Trade;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The order the teacher sees the alternatives in. The engine may give a costlier one first,
 * when it was not proven best within its work limit.
 */
class CheapestFirstTest {

    private static Alternative paying(int lessonsAlone, int preferenceSteps, int travelMinutes) {
        Timetable timetable = new Timetable(1L, List.of(), List.of(), false, false);
        return new Alternative(timetable, new Trade(lessonsAlone, preferenceSteps, travelMinutes));
    }

    @Test
    void groupingCountsBeforePreferenceAndPreferenceBeforeTravel() {
        Alternative travelsLess = paying(0, 6, -30);
        Alternative fewerSteps = paying(0, 3, 40);
        Alternative aloneMore = paying(1, 0, 0);
        Alternative sameStepsMoreTravel = paying(0, 6, 10);

        assertThat(List.of(aloneMore, sameStepsMoreTravel, fewerSteps, travelsLess).stream()
                .sorted(DefaultScheduleService.CHEAPEST_FIRST)
                .toList())
                .containsExactly(fewerSteps, travelsLess, sameStepsMoreTravel, aloneMore);
    }
}
