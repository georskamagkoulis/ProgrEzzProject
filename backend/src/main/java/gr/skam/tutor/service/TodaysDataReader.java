package gr.skam.tutor.service;

import java.util.List;
import java.util.stream.Collectors;

import gr.skam.tutor.entity.LessonDuration;
import gr.skam.tutor.entity.OfferedHours;
import gr.skam.tutor.entity.WindowKind;
import gr.skam.tutor.repository.LessonDurationRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TeacherTimeWindowRepository;
import org.springframework.stereotype.Component;

/**
 * Reads the teacher's data that saved timetables are compared with. Called only within the
 * transaction of a reader of timetables, so both come from the same moment, and the students'
 * makeup hours load lazily in that transaction.
 */
@Component
class TodaysDataReader {

    private final TeacherTimeWindowRepository windows;
    private final LessonDurationRepository durations;
    private final SavedWishes wishes;
    private final StudentRepository students;

    TodaysDataReader(TeacherTimeWindowRepository windows, LessonDurationRepository durations,
            SavedWishes wishes, StudentRepository students) {
        this.windows = windows;
        this.durations = durations;
        this.wishes = wishes;
        this.students = students;
    }

    /**
     * Reads one teacher's data.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the data; empty lists for a teacher with none
     */
    TodaysData of(Long teacherId) {
        WindowsByKind week = new WindowsByKind(windows.findInWeekOrder(teacherId));
        // Joining with nothing taken out merges windows that touch: 16-18 and 18-20 hold a
        // lesson at 17:30.
        return new TodaysData(
                OfferedHours.compute(week.intervals(WindowKind.WORK), List.of()),
                week.intervals(WindowKind.BLOCKED),
                OfferedHours.compute(week.intervals(WindowKind.MAKEUP), List.of()),
                durations.findByTeacherIdOrderByGroupSizeAsc(teacherId).stream()
                        .collect(Collectors.toMap(LessonDuration::getGroupSize,
                                LessonDuration::getMinutes)),
                wishes.of(teacherId),
                students.findByTeacherIdOrderByContactFullNameAsc(teacherId));
    }
}
