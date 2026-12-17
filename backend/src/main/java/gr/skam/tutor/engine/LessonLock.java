package gr.skam.tutor.engine;

import java.util.Objects;

/**
 * A lesson the teacher locked, with the id of the stored lock so that a lock set aside can be
 * named back to the teacher.
 *
 * @param id the stored lock's id, reported back with a lock set aside; which lock is newer is
 *           told by the order of {@link Adjustments#locked()}, not by the id, which only breaks
 *           ties in the order of the report
 * @param lesson the lesson as it was locked: subject, time, host, host region and students
 */
public record LessonLock(long id, PlacedLesson lesson) {

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if {@code lesson} is {@code null}
     */
    public LessonLock {
        Objects.requireNonNull(lesson, "lesson");
    }
}
