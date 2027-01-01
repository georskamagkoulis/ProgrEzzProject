package gr.skam.tutor.service;

import java.util.Comparator;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.Trade;
import gr.skam.tutor.engine.Score;

/** What an alternative pays against the best timetable, and the order the app shows them in. */
final class Trades {

    /**
     * Alternatives cheapest first, by the order of the weights (decision Ρ): lessons alone,
     * then the teacher's wishes, then steps down the preferences, then minutes of travel.
     */
    static final Comparator<Alternative> CHEAPEST_FIRST = Comparator
            .comparingInt((Alternative alternative) -> alternative.pays().lessonsAlone())
            .thenComparingInt(alternative -> alternative.pays().brokenWishes())
            .thenComparingInt(alternative -> alternative.pays().preferenceSteps())
            .thenComparingInt(alternative -> alternative.pays().travelMinutes());

    private Trades() {
        // Static helper only.
    }

    /** How much worse the alternative is, weight by weight; negative where it gains. */
    static Trade pays(Score best, Score alternative) {
        return new Trade(
                Math.toIntExact(alternative.groupingCost() - best.groupingCost()),
                Math.toIntExact(alternative.brokenWishes() - best.brokenWishes()),
                Math.toIntExact(alternative.preferenceCost() - best.preferenceCost()),
                Math.toIntExact(alternative.travelMinutes() - best.travelMinutes()));
    }
}
