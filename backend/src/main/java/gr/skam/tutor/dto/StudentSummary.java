package gr.skam.tutor.dto;

import gr.skam.tutor.entity.Grade;

/**
 * A student in the teacher's list.
 *
 * @param id the student's id
 * @param fullName the student's name
 * @param grade the school grade
 * @param region the region's name
 */
public record StudentSummary(Long id, String fullName, Grade grade, String region) {
}
