package gr.skam.tutor.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableGap;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.SavedLesson;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.repository.SavedTimetableRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads a saved timetable with today's names of its students, subjects and regions, and how
 * it differs from today's data, in one read-only transaction, so all come from the same
 * moment: {@code REPEATABLE_READ}, as {@link ScheduleInputReader}, or a region added between two
 * queries, with a wish about it, would have no name.
 */
@Component
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class SavedTimetableReader {

    private final SavedTimetableRepository timetables;
    private final TeacherNames names;
    private final TodaysDataReader today;

    SavedTimetableReader(SavedTimetableRepository timetables, TeacherNames names,
            TodaysDataReader today) {
        this.timetables = timetables;
        this.names = names;
        this.today = today;
    }

    /**
     * Reads one of a teacher's timetables.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param timetableId the timetable; must not be {@code null}
     * @return the timetable with names, or empty if there is none with that id or it is
     *         another teacher's
     * @throws NullPointerException if an argument is {@code null}
     */
    Optional<Timetable> read(Long teacherId, Long timetableId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(timetableId, "timetableId");
        return timetables.findByIdAndTeacherId(timetableId, teacherId)
                .map(timetable -> timetable(timetable, names.of(teacherId), today.of(teacherId)));
    }

    /**
     * A saved timetable with the names of the book, and how it differs from today's data;
     * also for {@link SavedBuildReader}.
     */
    static Timetable timetable(SavedTimetable timetable, NameBook names, TodaysData today) {
        List<TimetableLesson> lessons = timetable.getLessons().stream()
                .map(lesson -> lesson(lesson, names))
                .toList();
        List<TimetableGap> gaps = timetable.getGaps().stream()
                .map(gap -> new TimetableGap(gap.studentId(), names.student(gap.studentId()),
                        names.subject(gap.subjectId()), gap.missingLessons()))
                .toList();
        return new Timetable(timetable.getId(), lessons, gaps, timetable.isProvenBest(),
                timetable.needsRebuild(), TimetableChanges.of(timetable, today),
                UnkeptWishes.of(timetable.getLessons(), today.wishes(), names));
    }

    private static TimetableLesson lesson(SavedLesson lesson, NameBook names) {
        WeeklyInterval time = lesson.getInterval();
        LessonHome home = lesson.getHome();
        List<TimetableSeat> seats = lesson.getSeats().stream()
                .map(seat -> new TimetableSeat(seat.studentId(), names.student(seat.studentId()),
                        seat.preferenceRank()))
                .toList();
        return new TimetableLesson(lesson.getId(), time.day(), time.start(), time.end(),
                names.subject(lesson.getSubjectId()), names.student(home.hostStudentId()),
                names.region(home.regionId()), seats);
    }
}
