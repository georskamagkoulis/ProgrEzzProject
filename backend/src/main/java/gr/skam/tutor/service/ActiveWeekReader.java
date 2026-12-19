package gr.skam.tutor.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.engine.MakeupHours;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.repository.ActiveTimetableRepository;
import gr.skam.tutor.repository.SavedTimetableRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the active timetable and the data to rearrange it with, in one short read-only
 * transaction before the solver. {@code REPEATABLE_READ} for one snapshot, as in
 * {@link ScheduleInputReader}, whose read joins this transaction.
 *
 * <p>Only the students of the active timetable are checked and reach the engine: the others have
 * no lesson to move, and a new one whose data is not complete yet must not stop the teacher
 * from cancelling a lesson.
 */
@Component
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class ActiveWeekReader {

    /**
     * A lesson of the active timetable.
     *
     * @param id its id in the saved timetable
     * @param lesson the lesson, in the engine's form
     */
    record ActiveLesson(Long id, PlacedLesson lesson) {
    }

    /**
     * The active timetable and today's data.
     *
     * @param problem the engine's input, with the students of the active timetable only
     * @param lessons the lessons of the active timetable, in week order
     * @param makeupHours the hours for lessons made up, the teacher's and the students'
     * @param names today's names
     */
    record ActiveWeek(ScheduleProblem problem, List<ActiveLesson> lessons,
            MakeupHours makeupHours, NameBook names) {

        ActiveWeek {
            lessons = List.copyOf(lessons);
        }
    }

    private final ScheduleInputReader inputs;
    private final ActiveTimetableRepository choices;
    private final SavedTimetableRepository timetables;
    private final MakeupHoursLoader makeupHours;
    private final TeacherNames names;

    ActiveWeekReader(ScheduleInputReader inputs, ActiveTimetableRepository choices,
            SavedTimetableRepository timetables, MakeupHoursLoader makeupHours,
            TeacherNames names) {
        this.inputs = inputs;
        this.choices = choices;
        this.timetables = timetables;
        this.makeupHours = makeupHours;
        this.names = names;
    }

    /**
     * Reads a teacher's active week.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the active timetable, minus what deletions took out of it, and today's data
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     * @throws ScheduleNotReadyException if the readiness report for the students of the
     *         active timetable is not clean
     */
    ActiveWeek read(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        SavedTimetable active = choices.findById(teacherId)
                .flatMap(choice -> timetables.findByIdAndTeacherId(choice.getTimetableId(),
                        teacherId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "active timetable of " + teacherId));
        List<ActiveLesson> lessons = active.getLessons().stream()
                .map(saved -> new ActiveLesson(saved.getId(), SavedSchedules.lesson(saved)))
                .toList();
        Set<Long> studentIds = lessons.stream()
                .flatMap(taught -> taught.lesson().seats().stream())
                .map(Seat::learnerId)
                .collect(Collectors.toSet());
        return new ActiveWeek(inputs.readFor(teacherId, studentIds), lessons,
                makeupHours.load(teacherId, studentIds), names.of(teacherId));
    }
}
