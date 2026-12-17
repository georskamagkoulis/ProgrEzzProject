package gr.skam.tutor.engine;

import java.util.List;
import java.util.Objects;

/**
 * A time when a student may have no lesson of a subject: no lesson of the subject with the
 * student may overlap it, even by one slot. A lesson the teacher moves away from 16:00-17:00
 * therefore does not come back at 16:30 either.
 *
 * <p>If no other time fits the student, the lesson is left out of the timetable, never an
 * error.
 *
 * @param learnerId the student
 * @param subjectId the subject
 * @param time the forbidden time
 */
public record ForbiddenTime(long learnerId, long subjectId, WeekWindow time) {

    /**
     * Checks the time.
     *
     * @throws NullPointerException if {@code time} is {@code null}
     */
    public ForbiddenTime {
        Objects.requireNonNull(time, "time");
    }

    /**
     * Forbids a lesson's time to every student of it, for its subject: the whole lesson moves.
     *
     * @param lesson a lesson of a timetable
     * @return one forbidden time per student, in the order of the seats
     */
    public static List<ForbiddenTime> allOf(PlacedLesson lesson) {
        return lesson.seats().stream()
                .map(seat -> new ForbiddenTime(seat.learnerId(), lesson.subjectId(),
                        lesson.time()))
                .toList();
    }

    /**
     * Whether a lesson of the subject from {@code startSlot} to {@code endSlot} is forbidden to
     * the student: the one rule, for the model's candidates and for locked lessons alike.
     */
    boolean forbids(long lessonSubjectId, int startSlot, int endSlot) {
        return subjectId == lessonSubjectId
                && startSlot < time.endSlot() && time.startSlot() < endSlot;
    }

    /** Whether this time forbids a lesson: the student sits in it and {@link #forbids} holds. */
    boolean forbids(PlacedLesson lesson) {
        return lesson.seats().stream().anyMatch(seat -> seat.learnerId() == learnerId)
                && forbids(lesson.subjectId(), lesson.time().startSlot(),
                        lesson.time().endSlot());
    }
}
