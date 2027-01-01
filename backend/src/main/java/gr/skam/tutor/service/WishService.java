package gr.skam.tutor.service;

import gr.skam.tutor.dto.WishesInput;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/**
 * What a teacher would like of every timetable: the days for a region, and the most lessons on
 * a day.
 *
 * <p>Wishes, not rules: the engine keeps as many as it can without raising the cost of the
 * lessons left out, and before the students' preferred times. They count in the next build;
 * saved timetables stay as they are.
 */
public interface WishService {

    /**
     * Returns the teacher's wishes.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the wishes by region id and by day; empty lists for a teacher with none
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    WishesInput wishes(Long teacherId);

    /**
     * Replaces the teacher's wishes. The same wishes again, in any order, change nothing: the
     * timetables do not look out of date.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param input all the wishes; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws ResourceNotFoundException if there is no such teacher
     * @throws InvalidScheduleDataException with every problem found: more than ten wishes,
     *         missing parts, a region the teacher does not work in, a region or a day twice, or
     *         a region with all seven days
     */
    void replaceWishes(Long teacherId, WishesInput input);
}
