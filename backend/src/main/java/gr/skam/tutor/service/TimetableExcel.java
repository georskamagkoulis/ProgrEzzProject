package gr.skam.tutor.service;

import java.time.LocalDate;

import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/**
 * The timetable in use as an Excel file (.xlsx), one row per lesson. The files hold names of
 * students, many of them minors: they are made when asked for, and the server keeps no copy.
 */
public interface TimetableExcel {

    /**
     * Writes the lessons of every week.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the content of the file
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     */
    byte[] everyWeek(Long teacherId);

    /**
     * Writes the lessons of one week, with dates. Lessons at another time than usual say so,
     * and those that do not take place are listed at their usual time.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param weekStart the Monday of the week; must not be {@code null}
     * @return the content of the file
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvalidScheduleDataException if {@code weekStart} is not a Monday
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     */
    byte[] week(Long teacherId, LocalDate weekStart);
}
