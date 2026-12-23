package gr.skam.tutor.service;

import java.time.LocalDate;

import gr.skam.tutor.dto.TeachingWeek;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/** Single weeks of the active timetable, with the changes the teacher confirmed. */
public interface TeachingWeekService {

    /**
     * Returns the week of today, Monday to Sunday, as {@link #week} does.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the week
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     */
    TeachingWeek currentWeek(Long teacherId);

    /**
     * Returns a week as it will be, or was, taught.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param weekStart the Monday of the week, past or future; must not be {@code null}
     * @return the week, with today's names; the changes of an earlier active timetable are
     *         not in it
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvalidScheduleDataException if {@code weekStart} is not a Monday
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     */
    TeachingWeek week(Long teacherId, LocalDate weekStart);

    /**
     * Takes back every confirmed change of a week, all together: it is again as in the active
     * timetable, and its cancellations no longer count. A week without changes stays as it is.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param weekStart the Monday of the week; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvalidScheduleDataException if {@code weekStart} is not a Monday, or the usual
     *         time of a changed lesson, or its time this week, has come
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     */
    void undo(Long teacherId, LocalDate weekStart);
}
