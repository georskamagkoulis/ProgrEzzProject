package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.Score;
import gr.skam.tutor.engine.UnplacedLesson;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.SavedGap;
import gr.skam.tutor.entity.SavedScore;
import gr.skam.tutor.entity.SavedSeat;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.SavedTimetableRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves the timetables the engine built as the teacher's drafts, in place of the earlier
 * drafts, and reads them back, in one transaction after the solver. The active timetable is
 * never touched.
 */
@Component
@Transactional
class TimetableDrafts {

    private final SavedTimetableRepository timetables;
    private final TeacherRepository teachers;
    private final SavedTimetableReader reader;
    private final Clock clock;

    TimetableDrafts(SavedTimetableRepository timetables, TeacherRepository teachers,
            SavedTimetableReader reader, Clock clock) {
        this.timetables = timetables;
        this.teachers = teachers;
        this.reader = reader;
        this.clock = clock;
    }

    /**
     * Deletes the teacher's drafts, saves new ones and returns them with names.
     *
     * <p>Locks the teacher's row first, so two builds of the same teacher (a double press of
     * the button) and {@link TimetableService#activate} run one after the other: each build
     * replaces the drafts of the one before, and reads its own drafts back in the same
     * transaction, before any other build can delete them.
     *
     * <p>Clears the persistence context (the bulk delete of the drafts): call it outside any
     * transaction, as {@link ScheduleService} does, or entities a caller loaded earlier would
     * no longer be saved.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param schedules the engine's timetables, the best first
     * @return the new drafts, in the order of {@code schedules}
     * @throws NullPointerException if an argument is {@code null}
     * @throws ResourceNotFoundException if the teacher was deleted while the solver ran
     * @throws DataIntegrityViolationException if a student or subject of a timetable was
     *         deleted while the solver ran; the transaction rolls back, so the earlier drafts
     *         stay as they were
     */
    List<Timetable> replaceDrafts(Long teacherId, List<Schedule> schedules) {
        Objects.requireNonNull(teacherId, "teacherId");
        teachers.lockById(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("teacher " + teacherId));
        timetables.deleteDrafts(teacherId);
        Teacher teacher = teachers.getReferenceById(teacherId);
        Instant now = clock.instant();
        List<Long> ids = schedules.stream()
                .map(schedule -> timetables.save(draft(teacher, now, schedule)).getId())
                .toList();
        // Inserts now, inside this transaction: a refused row fails here, not at commit.
        timetables.flush();
        return ids.stream()
                .map(id -> reader.read(teacherId, id).orElseThrow(
                        () -> new IllegalStateException("Draft " + id + " not found")))
                .toList();
    }

    private static SavedTimetable draft(Teacher teacher, Instant now, Schedule schedule) {
        Score score = schedule.score();
        SavedTimetable timetable = new SavedTimetable(teacher, now, schedule.provenBest(),
                new SavedScore(Math.toIntExact(score.placementCost()),
                        Math.toIntExact(score.groupingCost()),
                        Math.toIntExact(score.preferenceCost()),
                        Math.toIntExact(score.travelMinutes())));
        schedule.lessons().forEach(lesson -> addLesson(timetable, lesson));
        schedule.unplaced().forEach(gap -> timetable.addGap(gap(gap)));
        return timetable;
    }

    private static void addLesson(SavedTimetable timetable, PlacedLesson lesson) {
        WeekWindow time = lesson.time();
        List<SavedSeat> seats = lesson.seats().stream()
                .map(seat -> new SavedSeat(seat.learnerId(), seat.preferenceRank()))
                .toList();
        timetable.addLesson(lesson.subjectId(),
                new WeeklyInterval(time.day(), time.start(), time.end()),
                new LessonHome(lesson.hostLearnerId(), lesson.regionId()), seats);
    }

    private static SavedGap gap(UnplacedLesson gap) {
        return new SavedGap(gap.learnerId(), gap.subjectId(), gap.missing());
    }
}
