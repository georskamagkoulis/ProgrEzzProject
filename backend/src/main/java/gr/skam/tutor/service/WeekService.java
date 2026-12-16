package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/** A teacher's weekly time windows and the hours offered to students. */
public interface WeekService {

    /**
     * Replaces the teacher's whole week.
     *
     * <p>Students' preferences are kept even if they fall outside the new hours; find them
     * with {@link ReadinessService#check}.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param input working, blocked and spare windows; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}, a programming error
     * @throws ResourceNotFoundException if the teacher does not exist
     * @throws InvalidScheduleDataException listing every invalid window: wrong order, off the
     *         quarter hour, overlapping another of its list, or spare hours that overlap
     *         working or blocked hours
     */
    void replaceWeek(Long teacherId, WeekInput input);

    /**
     * Returns the hours offered to students: working hours minus blocked hours. This is what
     * the student form shows as choices.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the offered intervals, Monday first; empty for an unknown teacher or an empty week
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    List<WeeklyInterval> offeredHours(Long teacherId);
}
