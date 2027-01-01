package gr.skam.tutor.service;

import java.util.List;
import java.util.stream.Stream;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.Trade;
import gr.skam.tutor.dto.WishesNotKept;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The order the teacher sees the alternatives in. The engine may give a costlier one first,
 * when it was not proven best within its work limit.
 */
class CheapestFirstTest {

    private static Alternative paying(int lessonsAlone, int brokenWishes, int preferenceSteps,
            int travelMinutes) {
        Timetable timetable = new Timetable(1L, List.of(), List.of(), false, false, List.of(),
                WishesNotKept.NONE);
        return new Alternative(timetable,
                new Trade(lessonsAlone, brokenWishes, preferenceSteps, travelMinutes));
    }

    @Test
    void groupingCountsFirstThenWishesThenPreferenceThenTravel() {
        Alternative travelsLess = paying(0, 0, 6, -30);
        Alternative fewerSteps = paying(0, 0, 3, 40);
        Alternative aloneMore = paying(1, 0, 0, 0);
        Alternative breaksAWish = paying(0, 1, 0, 0);
        Alternative sameStepsMoreTravel = paying(0, 0, 6, 10);

        assertThat(Stream.of(aloneMore, breaksAWish, sameStepsMoreTravel, fewerSteps, travelsLess)
                .sorted(Trades.CHEAPEST_FIRST)
                .toList())
                .containsExactly(fewerSteps, travelsLess, sameStepsMoreTravel, breaksAWish,
                        aloneMore);
    }
}
