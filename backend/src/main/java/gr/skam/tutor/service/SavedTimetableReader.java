package gr.skam.tutor.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableGap;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.SavedGap;
import gr.skam.tutor.entity.SavedLesson;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.Subject;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.repository.RegionRepository;
import gr.skam.tutor.repository.SavedTimetableRepository;
import gr.skam.tutor.repository.SubjectRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads a saved timetable with today's names of its students, subjects and regions, in one
 * read-only transaction, so the names and the timetable come from the same moment.
 */
@Component
@Transactional(readOnly = true)
class SavedTimetableReader {

    private final SavedTimetableRepository timetables;
    private final StudentService students;
    private final SubjectRepository subjects;
    private final RegionRepository regions;

    SavedTimetableReader(SavedTimetableRepository timetables, StudentService students,
            SubjectRepository subjects, RegionRepository regions) {
        this.timetables = timetables;
        this.students = students;
        this.subjects = subjects;
        this.regions = regions;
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
                .map(timetable -> names(teacherId).timetable(timetable));
    }

    private Names names(Long teacherId) {
        return new Names(
                students.list(teacherId).stream()
                        .collect(Collectors.toMap(StudentSummary::id, Function.identity())),
                subjects.findByTeacherIdOrderByNameAsc(teacherId).stream()
                        .collect(Collectors.toMap(Subject::getId, Subject::getName)),
                regions.findAllByOrderByNameAsc().stream()
                        .collect(Collectors.toMap(Region::getId, Region::getName)));
    }

    /**
     * Puts names on a timetable's ids. The database deletes a student's seats, gaps and
     * hosted lessons with the student, so every id has a name; a missing one is a bug.
     */
    private record Names(Map<Long, StudentSummary> studentsById,
            Map<Long, String> subjectNamesById, Map<Long, String> regionNamesById) {

        Timetable timetable(SavedTimetable timetable) {
            List<TimetableLesson> lessons = timetable.getLessons().stream()
                    .map(this::lesson)
                    .toList();
            List<TimetableGap> gaps = timetable.getGaps().stream()
                    .map(this::gap)
                    .toList();
            return new Timetable(timetable.getId(), lessons, gaps, timetable.isProvenBest(),
                    timetable.needsRebuild());
        }

        private TimetableLesson lesson(SavedLesson lesson) {
            WeeklyInterval time = lesson.getInterval();
            LessonHome home = lesson.getHome();
            List<TimetableSeat> seats = lesson.getSeats().stream()
                    .map(seat -> new TimetableSeat(seat.studentId(),
                            student(seat.studentId()).fullName(), seat.preferenceRank()))
                    .toList();
            return new TimetableLesson(time.day(), time.start(), time.end(),
                    name(subjectNamesById, lesson.getSubjectId(), "subject"),
                    student(home.hostStudentId()).fullName(),
                    name(regionNamesById, home.regionId(), "region"), seats);
        }

        private TimetableGap gap(SavedGap gap) {
            return new TimetableGap(gap.studentId(), student(gap.studentId()).fullName(),
                    name(subjectNamesById, gap.subjectId(), "subject"), gap.missingLessons());
        }

        private StudentSummary student(Long id) {
            return Optional.ofNullable(studentsById.get(id))
                    .orElseThrow(() -> new IllegalStateException("No name for student " + id));
        }

        private static String name(Map<Long, String> namesById, Long id, String kind) {
            return Optional.ofNullable(namesById.get(id))
                    .orElseThrow(() -> new IllegalStateException("No name for " + kind + " "
                            + id));
        }
    }
}
