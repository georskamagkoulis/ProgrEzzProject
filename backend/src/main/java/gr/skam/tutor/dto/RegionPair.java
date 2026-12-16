package gr.skam.tutor.dto;

/**
 * Two regions, named, such as a pair still missing a travel time.
 *
 * @param region one region's name
 * @param otherRegion the other region's name
 */
public record RegionPair(String region, String otherRegion) {
}
