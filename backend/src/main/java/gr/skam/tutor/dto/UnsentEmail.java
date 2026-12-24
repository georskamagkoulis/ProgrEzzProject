package gr.skam.tutor.dto;

import java.time.LocalDate;

import gr.skam.tutor.entity.EmailKind;

/**
 * An email to a student that did not leave at the first try.
 *
 * @param studentId the student
 * @param fullName the student's name
 * @param kind what it is about
 * @param weekStart the Monday of the week it is about; {@code null} if it is not about one
 * @param givenUp {@code true} if it will not be tried again: the teacher should tell them
 */
public record UnsentEmail(Long studentId, String fullName, EmailKind kind, LocalDate weekStart,
        boolean givenUp) {

    /**
     * Creates one from the week as it is stored.
     *
     * @param studentId the student
     * @param fullName the student's name
     * @param kind what it is about
     * @param week the Monday of the week as {@code yyyy-MM-dd}, or empty
     * @param givenUp whether it will not be tried again
     */
    public UnsentEmail(Long studentId, String fullName, EmailKind kind, String week,
            boolean givenUp) {
        this(studentId, fullName, kind, week.isEmpty() ? null : LocalDate.parse(week), givenUp);
    }
}
