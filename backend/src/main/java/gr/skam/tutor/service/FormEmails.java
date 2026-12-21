package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.FormPausedException;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.StudentRepository;
import org.springframework.stereotype.Component;

/**
 * Checks the email of an answer sent with a teacher's form or a personal link. Each answer
 * "already a student's" tells whoever has the link who has lessons with the teacher, and so
 * does a new email that goes through. So each day a form allows {@link #TRIES_A_DAY} of them:
 * emails found taken, and new emails of a personal link. After that the form pauses: every new
 * student and every new email gets the same answer, taken or not, until the next day or until
 * the teacher makes a new link. A new student with a free email is not counted: it stays, for
 * the teacher to see.
 *
 * <p>A new link stops whoever had the old one, but not whoever holds a personal link: so each
 * personal link also has {@link #NEW_EMAILS_A_DAY} new emails a day of its own, which a new
 * link does not give back. To pause the form again, someone needs several students of their
 * own, each one the teacher sees and can delete.
 *
 * <p>The days are kept in memory, per teacher, so a restart forgets them. The map is this
 * singleton's only mutable state, safe across threads; its keys are the teachers, so it stays
 * small.
 */
@Component
class FormEmails {

    /** A real student needs one, after a typing slip or a new email. */
    static final int TRIES_A_DAY = 10;

    /** New emails a day of one personal link. */
    static final int NEW_EMAILS_A_DAY = 3;

    private static final Duration DAY = Duration.ofHours(24);

    private final StudentRepository students;
    private final Clock clock;
    private final Map<Long, Day> daysByTeacher = new ConcurrentHashMap<>();
    private final Map<Long, Day> daysByStudent = new ConcurrentHashMap<>();

    FormEmails(StudentRepository students, Clock clock) {
        this.students = students;
        this.clock = clock;
    }

    /** The tries of one form, or the new emails of one student, since the first of the day. */
    private record Day(Instant end, int tries) {
    }

    /**
     * Checks the email of a new student. Call it with the teacher's row locked, once nothing
     * else in the answer is wrong.
     *
     * @throws FormPausedException if the form has had its tries today, whatever the email
     * @throws InvalidScheduleDataException with {@code email DUPLICATE}, counted as a try
     */
    void checkNew(Long teacherId, String email) {
        requireOpen(teacherId);
        if (students.existsByTeacherIdAndContactEmail(teacherId, Emails.normalize(email))) {
            count(daysByTeacher, teacherId);
            throw taken();
        }
    }

    /**
     * Checks the email of a changed answer: the same email is not a try, a new one is, taken
     * or not. Call it with the teacher's row locked, once nothing else in the answer is wrong.
     *
     * @throws FormPausedException if the email is new and the form has had its tries today,
     *         or this student their new emails
     * @throws InvalidScheduleDataException with {@code email DUPLICATE} if another student
     *         has the new email
     */
    void checkChange(Long teacherId, Student student, String email) {
        String normalized = Emails.normalize(email);
        if (!normalized.equals(student.getEmail())) {
            Long studentId = student.getId();
            if (isUsedUp(daysByTeacher, teacherId, TRIES_A_DAY)
                    || isUsedUp(daysByStudent, studentId, NEW_EMAILS_A_DAY)) {
                throw new FormPausedException(teacherId);
            }
            count(daysByTeacher, teacherId);
            count(daysByStudent, studentId);
            if (students.existsByTeacherIdAndContactEmailAndIdNot(teacherId, normalized,
                    studentId)) {
                throw taken();
            }
        }
    }

    /** Gives the form all its tries again: the teacher has made a new link. */
    void forget(Long teacherId) {
        daysByTeacher.remove(teacherId);
    }

    private void requireOpen(Long teacherId) {
        if (isUsedUp(daysByTeacher, teacherId, TRIES_A_DAY)) {
            throw new FormPausedException(teacherId);
        }
    }

    private boolean isUsedUp(Map<Long, Day> days, Long id, int max) {
        Day day = days.get(id);
        return day != null && day.end().isAfter(clock.instant()) && day.tries() >= max;
    }

    private void count(Map<Long, Day> days, Long id) {
        Instant now = clock.instant();
        days.merge(id, new Day(now.plus(DAY), 1),
                (old, first) -> old.end().isAfter(now)
                        ? new Day(old.end(), old.tries() + 1) : first);
    }

    private static InvalidScheduleDataException taken() {
        return new InvalidScheduleDataException(
                List.of(new DataProblem("email", ProblemCode.DUPLICATE)));
    }
}
