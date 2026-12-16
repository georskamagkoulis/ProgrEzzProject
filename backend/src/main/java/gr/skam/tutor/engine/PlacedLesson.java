package gr.skam.tutor.engine;

import java.util.List;
import java.util.Objects;

/**
 * A lesson in the timetable.
 *
 * @param subjectId the subject taught
 * @param time when the lesson takes place
 * @param hostLearnerId the student at whose home the lesson takes place; one of the seats
 * @param regionId the host's region, where the teacher travels
 * @param seats the students, in ascending id order; as many as the lesson's group size
 */
public record PlacedLesson(long subjectId, WeekWindow time, long hostLearnerId, long regionId,
        List<Seat> seats) {

    /**
     * Keeps an unmodifiable copy of the seats.
     *
     * @throws NullPointerException if {@code time} or {@code seats} is {@code null}
     */
    public PlacedLesson {
        Objects.requireNonNull(time, "time");
        seats = List.copyOf(seats);
    }
}
