package gr.skam.tutor.service;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.RegionOption;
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
     * @param input working, blocked and spare windows, and the school's region; must not be
     *              {@code null}
     * @throws NullPointerException if an argument is {@code null}, a programming error
     * @throws ResourceNotFoundException if the teacher does not exist
     * @throws InvalidScheduleDataException listing every invalid window: wrong order, off the
     *         quarter hour, overlapping another of its list, or spare hours that overlap
     *         working or blocked hours; and a school region that is missing although there
     *         are blocked hours, or unknown
     */
    void replaceWeek(Long teacherId, WeekInput input);

    /**
     * Returns the teacher's whole week, as {@link #replaceWeek} takes it.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return every window, Monday first in each list; empty lists before the first
     *         {@link #replaceWeek}
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ResourceNotFoundException if the teacher does not exist
     */
    WeekInput week(Long teacherId);

    /**
     * Returns the tutoring school's hours, the teacher's blocked windows.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the school's hours, Monday first; empty for an unknown teacher or one without
     *         a school
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    List<WeeklyInterval> schoolHours(Long teacherId);

    /**
     * Returns the spare hours, kept only for lessons made up after a cancellation. The student
     * form asks which of them the student could make, apart from the offered hours.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the spare hours, Monday first; empty for an unknown teacher or one without any
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    List<WeeklyInterval> spareHours(Long teacherId);

    /**
     * Returns the tutoring school's region.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the region; empty for an unknown teacher or one without school hours
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    Optional<RegionOption> schoolRegion(Long teacherId);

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
