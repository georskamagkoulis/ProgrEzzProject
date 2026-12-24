package gr.skam.tutor.service;

import gr.skam.tutor.dto.HoursNews;
import gr.skam.tutor.dto.SeenHoursNews;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.TimetablesChangedException;

/**
 * Tells students their weekly hours by email, when the teacher asks for it and never before.
 * Changes of single weeks are not told here.
 */
public interface HoursNewsService {

    /**
     * Finds the students who do not know their hours in the timetable in use.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return who would get an email now, and who cannot
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ResourceNotFoundException if the teacher uses no timetable yet, or is unknown
     */
    HoursNews news(Long teacherId);

    /**
     * Emails their hours to the students who do not know them and have confirmed their address.
     * The emails leave a little later, and are tried again if the mail server is down. From now
     * on these students count as told, unless their email is given up in the end.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param seen what the teacher saw; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws ResourceNotFoundException if the teacher uses no timetable yet, or is unknown
     * @throws TimetablesChangedException if the timetable or the students are not the ones the
     *         teacher saw, as after a second press: nobody gets an email
     */
    void send(Long teacherId, SeenHoursNews seen);
}
