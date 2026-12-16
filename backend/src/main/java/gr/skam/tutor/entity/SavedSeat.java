package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * A student in a saved lesson.
 *
 * @param studentId the student; must not be {@code null}
 * @param preferenceRank the rank of the student's preference the lesson falls in, 1 for the
 *                       first choice
 */
@Embeddable
public record SavedSeat(
        @Column(name = "student_id", nullable = false)
        Long studentId,
        @Column(name = "preference_rank", nullable = false)
        int preferenceRank) {

    /**
     * Checks the seat as it is created, from code or from the database.
     *
     * @throws NullPointerException if {@code studentId} is {@code null}
     * @throws IllegalArgumentException if {@code preferenceRank} is less than 1
     */
    public SavedSeat {
        Objects.requireNonNull(studentId, "studentId");
        if (preferenceRank < 1) {
            throw new IllegalArgumentException("ranks start at 1: " + preferenceRank);
        }
    }
}
