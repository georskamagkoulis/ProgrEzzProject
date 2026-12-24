package gr.skam.tutor.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Who must be told how one week differs from the timetable, as {@link HoursNews} for the hours
 * of every week. Both lists are sorted by name, and at least one has a student.
 *
 * @param weekStart the Monday of the week
 * @param toEmail those who will get an email
 * @param unconfirmed those who will not, until they confirm their address
 */
public record WeekNews(LocalDate weekStart, List<StudentInWeek> toEmail,
        List<StudentInWeek> unconfirmed) {

    /** Keeps unmodifiable copies of the lists. */
    public WeekNews {
        toEmail = List.copyOf(toEmail);
        unconfirmed = List.copyOf(unconfirmed);
    }
}
