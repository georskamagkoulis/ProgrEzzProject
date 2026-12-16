package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Where a saved lesson takes place: at a student's home, in that student's region.
 *
 * @param hostStudentId the student whose home it is; must not be {@code null}
 * @param regionId the host's region when the timetable was built; must not be {@code null}
 */
@Embeddable
public record LessonHome(
        @Column(name = "host_student_id", nullable = false)
        Long hostStudentId,
        @Column(name = "region_id", nullable = false)
        Long regionId) {

    /**
     * Checks the place as it is created, from code or from the database.
     *
     * @throws NullPointerException if an id is {@code null}
     */
    public LessonHome {
        Objects.requireNonNull(hostStudentId, "hostStudentId");
        Objects.requireNonNull(regionId, "regionId");
    }
}
