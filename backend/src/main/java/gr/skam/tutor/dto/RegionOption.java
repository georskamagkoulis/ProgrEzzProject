package gr.skam.tutor.dto;

/**
 * A region in a pick list.
 *
 * @param id the region's id, to submit
 * @param name the region's name, to show
 */
public record RegionOption(Long id, String name) {
}
