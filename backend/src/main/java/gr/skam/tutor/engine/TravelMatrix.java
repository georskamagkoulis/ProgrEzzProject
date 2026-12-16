package gr.skam.tutor.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Travel minutes between any two regions, looked up in either direction. Immutable.
 *
 * <p>Inside one region the time is 0. A pair that was never given is not assumed to be 0: it
 * is an error, because a wrong 0 would let the engine put two far-apart lessons back to back.
 */
public final class TravelMatrix {

    private final Map<Set<Long>, Integer> minutesByPair;

    /**
     * Builds the matrix from the teacher's trips.
     *
     * @param trips one entry per pair of regions, in either direction; may be empty
     * @throws IllegalArgumentException if a pair appears twice
     */
    public TravelMatrix(List<RegionTrip> trips) {
        Map<Set<Long>, Integer> byPair = new HashMap<>();
        for (RegionTrip trip : trips) {
            Set<Long> pair = Set.of(trip.regionId(), trip.otherRegionId());
            if (byPair.put(pair, trip.minutes()) != null) {
                throw new IllegalArgumentException("trip given twice: " + pair);
            }
        }
        this.minutesByPair = Map.copyOf(byPair);
    }

    /**
     * Tells whether the travel time between two regions is known.
     *
     * @param regionId one region
     * @param otherRegionId the other region
     * @return {@code true} for the same region or a pair that was given
     */
    boolean knows(long regionId, long otherRegionId) {
        return regionId == otherRegionId
                || minutesByPair.containsKey(Set.of(regionId, otherRegionId));
    }

    /**
     * Returns the travel time between two regions.
     *
     * @param regionId one region
     * @param otherRegionId the other region
     * @return the minutes; 0 if both are the same region
     * @throws IllegalArgumentException if the pair was never given
     */
    int minutes(long regionId, long otherRegionId) {
        if (regionId == otherRegionId) {
            return 0;
        }
        Integer minutes = minutesByPair.get(Set.of(regionId, otherRegionId));
        if (minutes == null) {
            throw new IllegalArgumentException("unknown travel time between regions "
                    + regionId + " and " + otherRegionId);
        }
        return minutes;
    }

    /**
     * Two matrices are equal when they hold the same pairs with the same minutes, whatever
     * the direction or order in which the trips were given.
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof TravelMatrix matrix && minutesByPair.equals(matrix.minutesByPair);
    }

    @Override
    public int hashCode() {
        return minutesByPair.hashCode();
    }

    @Override
    public String toString() {
        return "TravelMatrix" + minutesByPair;
    }
}
