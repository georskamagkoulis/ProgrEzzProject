package gr.skam.tutor.engine;

import java.util.Objects;

/**
 * One subject a student takes.
 *
 * @param subjectId the subject; students are grouped only with others of the same subject
 * @param lessonsPerWeek how many lessons of this subject a week, at least 1; each on its own day
 * @param grouping alone, in a group, or either
 */
public record Course(long subjectId, int lessonsPerWeek, GroupChoice grouping) {

    /**
     * Checks the course as it is created.
     *
     * @throws NullPointerException if {@code grouping} is {@code null}
     * @throws IllegalArgumentException if {@code lessonsPerWeek} is less than 1
     */
    public Course {
        Objects.requireNonNull(grouping, "grouping");
        if (lessonsPerWeek < 1) {
            throw new IllegalArgumentException("lessonsPerWeek must be at least 1: "
                    + lessonsPerWeek);
        }
    }
}
