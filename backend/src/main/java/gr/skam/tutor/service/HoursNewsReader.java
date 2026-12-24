package gr.skam.tutor.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.entity.ActiveTimetable;
import gr.skam.tutor.entity.EmailTopic;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.ToldHours;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.ActiveTimetableRepository;
import gr.skam.tutor.repository.OutgoingEmailRepository;
import gr.skam.tutor.repository.SavedTimetableRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.ToldHoursRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compares the hours of the timetable in use with those each student was last told. Compares the
 * hours themselves, not versions: choosing another timetable and then the first one again is no
 * news to anyone. Runs in the caller's transaction, and fails at once without one.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class HoursNewsReader {

    private final ActiveTimetableRepository choices;
    private final SavedTimetableRepository timetables;
    private final StudentRepository students;
    private final ToldHoursRepository told;
    private final OutgoingEmailRepository emails;

    HoursNewsReader(ActiveTimetableRepository choices, SavedTimetableRepository timetables,
            StudentRepository students, ToldHoursRepository told,
            OutgoingEmailRepository emails) {
        this.choices = choices;
        this.timetables = timetables;
        this.students = students;
        this.told = told;
        this.emails = emails;
    }

    /** A student who does not know these hours, which are the ones they have now. */
    record Untold(Student student, WeeklyHours hours) {
    }

    /**
     * What there is to tell.
     *
     * @param timetable the timetable in use
     * @param untold by name; their addresses may not be confirmed
     */
    record Found(SavedTimetable timetable, List<Untold> untold) {
    }

    /**
     * Finds who does not know their hours.
     *
     * @throws ResourceNotFoundException if the teacher uses no timetable
     */
    Found read(Long teacherId) {
        SavedTimetable timetable = choices.findById(teacherId)
                .map(ActiveTimetable::getTimetableId)
                .flatMap(id -> timetables.findByIdAndTeacherId(id, teacherId))
                .orElseThrow(() -> new ResourceNotFoundException("active of " + teacherId));
        Map<Long, ToldHours> toldByStudent = told.findByTeacher(teacherId).stream()
                .collect(Collectors.toMap(ToldHours::getStudentId, Function.identity()));
        Set<Long> notArrived = emails.findStudentsOfGivenUp(teacherId, EmailTopic.WEEKLY_HOURS);
        List<Untold> untold = students.findByTeacherIdOrderByContactFullNameAsc(teacherId)
                .stream()
                .map(student -> new Untold(student, WeeklyHours.of(student.getId(), timetable)))
                .filter(now -> notArrived.contains(now.student().getId())
                        || isNews(now, Optional.ofNullable(
                                toldByStudent.get(now.student().getId()))))
                .sorted(Comparator.comparing(now -> now.student().getFullName(),
                        GreekOrder.names()))
                .toList();
        return new Found(timetable, untold);
    }

    /**
     * Having no lessons is news only to a student who was told something before. If the last was
     * that they have none, at an earlier address, they are told again: it may not have arrived.
     */
    private static boolean isNews(Untold now, Optional<ToldHours> before) {
        boolean known = before.filter(last -> last.isStill(now.student().getEmail(),
                now.hours().summary())).isPresent();
        return !known && (before.isPresent() || !now.hours().isEmpty());
    }
}
