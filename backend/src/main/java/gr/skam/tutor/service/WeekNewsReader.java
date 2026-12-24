package gr.skam.tutor.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import gr.skam.tutor.entity.EmailTopic;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.ToldWeek;
import gr.skam.tutor.repository.OutgoingEmailRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.ToldWeekRepository;
import gr.skam.tutor.repository.WeekLessonChangeRepository;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compares the weeks from this one on with what each student was last told of them, as
 * {@link HoursNewsReader} does for the hours of every week. Besides the weeks with changes it
 * looks at those that students were told of: a change taken back, or lost with its timetable,
 * is news to them. Runs in the caller's transaction, and fails at once without one.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class WeekNewsReader {

    private final WeekLessonsReader lessons;
    private final WeekLessonChangeRepository changes;
    private final StudentRepository students;
    private final ToldWeekRepository told;
    private final OutgoingEmailRepository emails;

    WeekNewsReader(WeekLessonsReader lessons, WeekLessonChangeRepository changes,
            StudentRepository students, ToldWeekRepository told,
            OutgoingEmailRepository emails) {
        this.lessons = lessons;
        this.changes = changes;
        this.students = students;
        this.told = told;
        this.emails = emails;
    }

    /**
     * A student who does not know that this is how their week is.
     *
     * @param mattersUntil when the last lesson begins that is changed, or that they were told
     *                     was: after that the email is of no use
     */
    record Untold(Student student, StudentWeek week, LocalDateTime mattersUntil) {
    }

    /**
     * What there is to tell of one week.
     *
     * @param weekStart the Monday of the week
     * @param untold by name, at least one; their addresses may not be confirmed
     */
    record Found(LocalDate weekStart, List<Untold> untold) {
    }

    /**
     * Finds the weeks that some student does not know, the nearest first.
     *
     * @return the weeks; empty also without a timetable in use
     */
    List<Found> read(Long teacherId, LocalDateTime now) {
        LocalDate thisWeek = WeekDates.mondayOf(now.toLocalDate());
        Map<ToldWeek.Key, ToldWeek> toldByKey = told.findByTeacherFrom(teacherId, thisWeek)
                .stream()
                .collect(Collectors.toMap(ToldWeek::getKey, Function.identity()));
        List<LocalDate> weeks = Stream.concat(
                        changes.findWeeksInUse(teacherId, thisWeek).stream(),
                        toldByKey.keySet().stream().map(ToldWeek.Key::weekStart))
                .distinct()
                .sorted()
                .toList();
        if (weeks.isEmpty()) {
            return List.of();
        }
        List<Student> everyone = students.findByTeacherIdOrderByContactFullNameAsc(teacherId)
                .stream()
                .sorted(Comparator.comparing(Student::getFullName, GreekOrder.names()))
                .toList();
        return weeks.stream()
                .map(week -> new Found(week,
                        untold(teacherId, week, everyone, toldByKey, now)))
                .filter(found -> !found.untold().isEmpty())
                .toList();
    }

    private List<Untold> untold(Long teacherId, LocalDate weekStart, Collection<Student> everyone,
            Map<ToldWeek.Key, ToldWeek> toldByKey, LocalDateTime now) {
        List<WeekLesson> week = lessons.read(teacherId, weekStart);
        Set<Long> notArrived = emails.findStudentsOfGivenUp(teacherId,
                EmailTopic.changesOf(weekStart));
        return everyone.stream()
                .flatMap(student -> untold(student,
                        StudentWeek.of(student.getId(), weekStart, week),
                        Optional.ofNullable(toldByKey.get(
                                new ToldWeek.Key(student.getId(), weekStart))),
                        notArrived.contains(student.getId())).stream())
                .filter(untold -> untold.mattersUntil().isAfter(now))
                .toList();
    }

    /**
     * A usual week is news only to a student who was told something else before. What they were
     * told counts for the time too: they may be waiting for a lesson made up on Friday that will
     * not be held, though its usual time was on Tuesday.
     */
    private static Optional<Untold> untold(Student student, StudentWeek week,
            Optional<ToldWeek> before, boolean givenUp) {
        boolean known = !givenUp && before
                .filter(last -> last.isStill(student.getEmail(), week.summary())).isPresent();
        return known ? Optional.empty()
                : Stream.concat(week.lastChange().stream(),
                                before.map(ToldWeek::getMattersUntil).stream())
                        .max(Comparator.naturalOrder())
                        .map(until -> new Untold(student, week, until));
    }
}
