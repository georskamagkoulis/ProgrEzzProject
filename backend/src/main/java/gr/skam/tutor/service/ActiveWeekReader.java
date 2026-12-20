package gr.skam.tutor.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.engine.MakeupHours;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;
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
     * A lesson of the active timetable that takes place.
     *
     * @param id its id in the saved timetable
     * @param lesson the lesson at its time this week, in the engine's form
     */
    record ActiveLesson(Long id, PlacedLesson lesson) {
    }

    /**
     * The active timetable in one week, and today's data.
     *
     * @param problem the engine's input, with the students of the active timetable only
     * @param week every lesson of the active timetable, as it stands this week
     * @param makeupHours the hours for lessons made up, the teacher's and the students'
     * @param names today's names
     */
    record ActiveWeek(ScheduleProblem problem, List<WeekLesson> week,
            MakeupHours makeupHours, NameBook names) {

        ActiveWeek {
            week = List.copyOf(week);
        }

        /** Whether the engine would get the same input; a name may have changed. */
        boolean sameFor(ActiveWeek other) {
            return problem.equals(other.problem) && week.equals(other.week)
                    && makeupHours.equals(other.makeupHours);
        }

        /** The lessons that take place this week, at their times this week. */
        List<ActiveLesson> lessons() {
            return week.stream()
                    .flatMap(lesson -> lesson.thisWeek().stream()
                            .map(thisWeek -> new ActiveLesson(lesson.id(), thisWeek)))
                    .toList();
        }
    }

    private final ScheduleInputReader inputs;
    private final WeekLessonsReader weeks;
    private final MakeupHoursLoader makeupHours;
    private final TeacherNames names;

    ActiveWeekReader(ScheduleInputReader inputs, WeekLessonsReader weeks,
            MakeupHoursLoader makeupHours, TeacherNames names) {
        this.inputs = inputs;
        this.weeks = weeks;
        this.makeupHours = makeupHours;
        this.names = names;
    }

    /**
     * Reads a teacher's active timetable in one week.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param weekStart the Monday of the week; must not be {@code null}
     * @return the active timetable, minus what deletions took out of it, and today's data
     * @throws NullPointerException if an argument is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     * @throws ScheduleNotReadyException if data a week needs is missing for the students
     *         of the active timetable
     */
    ActiveWeek read(Long teacherId, LocalDate weekStart) {
        List<WeekLesson> week = weeks.read(teacherId, weekStart);
        Set<Long> studentIds = week.stream()
                .flatMap(lesson -> lesson.usual().seats().stream())
                .map(Seat::learnerId)
                .collect(Collectors.toSet());
        return new ActiveWeek(inputs.readFor(teacherId, studentIds), week,
                makeupHours.load(teacherId, studentIds), names.of(teacherId));
    }
}
