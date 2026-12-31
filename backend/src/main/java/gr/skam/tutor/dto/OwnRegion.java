package gr.skam.tutor.dto;

/**
 * One of the regions a teacher works in.
 *
 * @param id the region's id
 * @param name the region's name
 * @param added whether the teacher added it by name, and so may correct the name; the ready
 *              regions are shared by all teachers
 */
public record OwnRegion(Long id, String name, boolean added) {
}
