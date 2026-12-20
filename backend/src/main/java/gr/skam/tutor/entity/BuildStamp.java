package gr.skam.tutor.entity;

import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * When a timetable was built, under which of the teacher's adjustments, and with which answers
 * of the students.
 *
 * @param createdAt when the data it was built from was read, before the solver ran; must not be
 *                  {@code null}
 * @param adjustmentsVersion the teacher's {@link Teacher#getAdjustmentsVersion()} read with the
 *                           data the engine used; never negative
 * @param answersVersion the teacher's {@link Teacher#getAnswersVersion()}, read likewise
 */
@Embeddable
public record BuildStamp(
        @Column(name = "created_at", nullable = false, updatable = false)
        Instant createdAt,
        @Column(name = "adjustments_version", nullable = false, updatable = false)
        int adjustmentsVersion,
        @Column(name = "answers_version", nullable = false, updatable = false)
        int answersVersion) {

    /**
     * Checks the stamp as it is created, from code or from the database.
     *
     * @throws NullPointerException if {@code createdAt} is {@code null}
     * @throws IllegalArgumentException if a version is negative
     */
    public BuildStamp {
        Objects.requireNonNull(createdAt, "createdAt");
        if (adjustmentsVersion < 0 || answersVersion < 0) {
            throw new IllegalArgumentException("a version is never negative: "
                    + adjustmentsVersion + ", " + answersVersion);
        }
    }
}
