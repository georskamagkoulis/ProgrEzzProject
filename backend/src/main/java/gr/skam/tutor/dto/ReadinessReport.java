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
 * @param regionsMissing the teacher has not said where they work, so no student can register
 * @param preferences stored preferences that no longer fit, by student name and rank
 * @param missingTravelTimes region pairs among the students and the tutoring school that have
 *                           no travel time
 */
public record ReadinessReport(boolean weekMissing, boolean durationsMissing,
        boolean schoolRegionMissing, boolean regionsMissing,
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
        return isReadyForAWeek() && !regionsMissing && preferences.isEmpty();
    }

    /**
     * Tells whether one week of an existing timetable can be rearranged. Preferences that no
     * longer fit do not stop it: a preference only narrows the teacher's hours, the spare ones
     * included, and never opens others, so no lesson moves outside them because of it.
     *
     * @return {@code true} if nothing the rearrangement needs is missing
     */
    public boolean isReadyForAWeek() {
        return !weekMissing && !durationsMissing && !schoolRegionMissing
                && missingTravelTimes.isEmpty();
    }
}
