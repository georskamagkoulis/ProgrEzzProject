package gr.skam.tutor.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.SavedLesson;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.TimePreference;
import gr.skam.tutor.entity.WeekLessonChange;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.ActiveTimetableRepository;
import gr.skam.tutor.repository.SavedTimetableRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.WeekLessonChangeRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Reads the lessons of the active timetable as they stand in one week. */
@Component
@Transactional(readOnly = true)
class WeekLessonsReader {

    /**
     * A lesson of the active timetable in one week.
     *
     * @param id its id in the saved timetable
     * @param usual the lesson as it is in the timetable
     * @param thisWeek the lesson at its time this week, its usual one unless a confirmed
     *                 change moved it; empty if it does not take place
     * @param cancellations how often it was cancelled this week
     */
    record WeekLesson(Long id, PlacedLesson usual, Optional<PlacedLesson> thisWeek,
            int cancellations) {

        /** Whether the lesson is at another time than usual this week, or not held at all. */
        boolean isChanged() {
            return !thisWeek.map(PlacedLesson::time).equals(Optional.of(usual.time()));
        }
    }

    private final ActiveTimetableRepository choices;
    private final SavedTimetableRepository timetables;
    private final WeekLessonChangeRepository changes;
    private final StudentRepository students;

    WeekLessonsReader(ActiveTimetableRepository choices, SavedTimetableRepository timetables,
            WeekLessonChangeRepository changes, StudentRepository students) {
        this.choices = choices;
        this.timetables = timetables;
        this.changes = changes;
        this.students = students;
    }

    /**
     * Reads one week.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param weekStart the Monday of the week; must not be {@code null}
     * @return every lesson of the active timetable, minus what deletions took out of it, in
     *         the order of the timetable
     * @throws NullPointerException if an argument is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     */
    List<WeekLesson> read(Long teacherId, LocalDate weekStart) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(weekStart, "weekStart");
        List<SavedLesson> usual = choices.findById(teacherId)
                .flatMap(choice -> timetables.findByIdAndTeacherId(choice.getTimetableId(),
                        teacherId))
                .map(SavedTimetable::getLessons)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "active timetable of " + teacherId));
        Map<Long, WeekLessonChange> changesById = changes.findByWeekStartAndLessonIdIn(
                        weekStart, usual.stream().map(SavedLesson::getId).toList()).stream()
                .collect(Collectors.toMap(WeekLessonChange::getLessonId, Function.identity()));
        Map<Long, Student> studentsById = studentsOf(teacherId, usual.stream()
                .filter(lesson -> changesById.containsKey(lesson.getId()))
                .flatMap(lesson -> lesson.getStudentIds().stream())
                .collect(Collectors.toSet()));
        return usual.stream()
                .map(lesson -> weekLesson(lesson,
                        Optional.ofNullable(changesById.get(lesson.getId())), studentsById))
                .toList();
    }

    /** The students of the changed lessons, for their ranks at the new times. */
    private Map<Long, Student> studentsOf(Long teacherId, Set<Long> studentIds) {
        Collection<Student> found = studentIds.isEmpty()
                ? List.of()
                : students.findByTeacherIdAndIdIn(teacherId, studentIds);
        return found.stream().collect(Collectors.toMap(Student::getId, Function.identity()));
    }

    private static WeekLesson weekLesson(SavedLesson saved, Optional<WeekLessonChange> change,
            Map<Long, Student> studentsById) {
        PlacedLesson usual = SavedSchedules.lesson(saved);
        return change
                .map(found -> new WeekLesson(saved.getId(), usual,
                        found.getInterval().map(time -> at(usual, time, studentsById)),
                        found.getCancellations()))
                .orElseGet(() -> new WeekLesson(saved.getId(), usual, Optional.of(usual), 0));
    }

    private static PlacedLesson at(PlacedLesson usual, WeeklyInterval time,
            Map<Long, Student> studentsById) {
        List<Seat> seats = usual.seats().stream()
                .map(seat -> new Seat(seat.learnerId(),
                        rankOf(studentsById.get(seat.learnerId()), time)))
                .toList();
        return new PlacedLesson(usual.subjectId(),
                new WeekWindow(time.day(), time.start(), time.end()), usual.hostLearnerId(),
                usual.regionId(), seats);
    }

    /** By today's preferences, as ranks are not stored: the first that holds the lesson. */
    private static int rankOf(Student student, WeeklyInterval time) {
        return student.getPreferences().stream()
                .filter(preference -> preference.getInterval().contains(time))
                .map(TimePreference::getPriority)
                .min(Comparator.naturalOrder())
                .orElse(Seat.NOT_A_PREFERENCE);
    }
}
