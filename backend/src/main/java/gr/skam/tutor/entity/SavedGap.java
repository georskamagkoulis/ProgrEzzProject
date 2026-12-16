package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Lessons of one student's subject that a saved timetable leaves out.
 *
 * @param studentId the student; must not be {@code null}
 * @param subjectId the subject; must not be {@code null}
 * @param missingLessons how many of the subject's weekly lessons are missing, at least 1
 */
@Embeddable
public record SavedGap(
        @Column(name = "student_id", nullable = false)
        Long studentId,
        @Column(name = "subject_id", nullable = false)
        Long subjectId,
        @Column(name = "missing_lessons", nullable = false)
        int missingLessons) {

    /**
     * Checks the gap as it is created, from code or from the database.
     *
     * @throws NullPointerException if an id is {@code null}
     * @throws IllegalArgumentException if {@code missingLessons} is less than 1
     */
    public SavedGap {
        Objects.requireNonNull(studentId, "studentId");
        Objects.requireNonNull(subjectId, "subjectId");
        if (missingLessons < 1) {
            throw new IllegalArgumentException("a gap misses at least one lesson");
        }
    }
}
