package gr.skam.tutor.dto;

import java.util.List;

/**
 * What still stops the engine from building a timetable from the teacher's data.
 *
 * @param weekMissing the teacher offers no hours at all
 * @param durationsMissing the teacher has not set lesson lengths
 * @param schoolRegionMissing the teacher has tutoring school hours but no school region, so the
 *                            route cannot reach the school (possible only for data stored
 *                            before the region existed)
 * @param preferences stored preferences that no longer fit, by student name and rank
 * @param missingTravelTimes region pairs among the students and the tutoring school that have
 *                           no travel time
 */
public record ReadinessReport(boolean weekMissing, boolean durationsMissing,
        boolean schoolRegionMissing,
        List<PreferenceIssue> preferences, List<RegionPair> missingTravelTimes) {

    /** Copies the lists. */
    public ReadinessReport {
        preferences = List.copyOf(preferences);
        missingTravelTimes = List.copyOf(missingTravelTimes);
    }

    /**
     * Tells whether nothing is missing or out of date.
     *
     * @return {@code true} if the teacher can build a timetable now
     */
    public boolean isReady() {
        return !weekMissing && !durationsMissing && !schoolRegionMissing && preferences.isEmpty()
                && missingTravelTimes.isEmpty();
    }
}
