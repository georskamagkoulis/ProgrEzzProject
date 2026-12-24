package gr.skam.tutor.dto;

import java.util.List;

/**
 * Who must be told their weekly hours: every student whose hours in the timetable in use are
 * not the ones last emailed to the address they have now, or whose last such email was given
 * up. Both lists are sorted by name.
 *
 * @param timetableId the timetable in use
 * @param needsRebuild whether a deletion took lessons or students out of it, as in
 *                     {@link Timetable}: a reason to think twice before emailing it
 * @param toEmail those who will get an email
 * @param unconfirmed those who will not, until they confirm their address: the teacher tells
 *                    them
 */
public record HoursNews(Long timetableId, boolean needsRebuild, List<StudentToTell> toEmail,
        List<StudentToTell> unconfirmed) {

    /** Keeps unmodifiable copies of the lists. */
    public HoursNews {
        toEmail = List.copyOf(toEmail);
        unconfirmed = List.copyOf(unconfirmed);
    }
}
