package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.SeenWeekNews;
import gr.skam.tutor.dto.WeekNews;
import gr.skam.tutor.exception.WeekChangedException;

/** Tells students the changes of single weeks by email, only when the teacher asks for it. */
public interface WeekNewsService {

    /**
     * Finds the weeks, from this one on, that some student does not know as they are: changed,
     * changed again, or as usual again after an email said otherwise. A student is
     * left out once all the lessons are past that changed, or that they were told would.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the nearest week first; empty if there is nothing to tell
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    List<WeekNews> news(Long teacherId);

    /**
     * Emails one week to the students who do not know it and have confirmed their address, as
     * {@link HoursNewsService#send} does for the hours of every week.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param seen what the teacher saw; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws WeekChangedException if the students to email are not the ones the teacher saw,
     *         as after a second press: nobody gets an email
     */
    void send(Long teacherId, SeenWeekNews seen);
}
