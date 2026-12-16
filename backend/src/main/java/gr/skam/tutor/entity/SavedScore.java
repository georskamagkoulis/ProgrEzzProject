package gr.skam.tutor.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * The engine's costs for a saved timetable, one per weight, lower is better. Kept to show what
 * an alternative gives up against the best timetable.
 *
 * @param placementCost lessons left out, a Γ΄ Λυκείου lesson counting three
 * @param groupingCost students who wanted a group but are alone
 * @param preferenceCost how far lessons fall from first choices, a Γ΄ Λυκείου student
 *                       counting three
 * @param travelMinutes the teacher's minutes on the road in the week
 */
@Embeddable
public record SavedScore(
        @Column(name = "placement_cost", nullable = false)
        int placementCost,
        @Column(name = "grouping_cost", nullable = false)
        int groupingCost,
        @Column(name = "preference_cost", nullable = false)
        int preferenceCost,
        @Column(name = "travel_minutes", nullable = false)
        int travelMinutes) {

    /**
     * Checks the costs as they are created, from code or from the database.
     *
     * @throws IllegalArgumentException if a cost is negative
     */
    public SavedScore {
        if (placementCost < 0 || groupingCost < 0 || preferenceCost < 0 || travelMinutes < 0) {
            throw new IllegalArgumentException("costs are never negative");
        }
    }
}
