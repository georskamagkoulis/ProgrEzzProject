package gr.skam.tutor.engine;

/**
 * The teacher's average travel time between two regions, the same in both directions.
 *
 * @param regionId one region
 * @param otherRegionId the other region, different from {@code regionId}
 * @param minutes the travel time in minutes, positive
 */
public record RegionTrip(long regionId, long otherRegionId, int minutes) {

    /**
     * Checks the trip as it is created.
     *
     * @throws IllegalArgumentException if both regions are the same or {@code minutes} is not
     *         positive; travel inside one region is always 0 and is not given
     */
    public RegionTrip {
        if (regionId == otherRegionId) {
            throw new IllegalArgumentException("a trip needs two regions: " + regionId);
        }
        if (minutes <= 0) {
            throw new IllegalArgumentException("minutes must be positive: " + minutes);
        }
    }
}
