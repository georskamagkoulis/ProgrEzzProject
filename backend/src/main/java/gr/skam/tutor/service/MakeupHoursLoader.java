package gr.skam.tutor.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.engine.MakeupHours;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.repository.StudentRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the hours for lessons made up, the teacher's and the students', in the engine's form.
 *
 * <p>Apart from {@link ScheduleProblemLoader} because a build must never see them. Read in the
 * transaction of {@link ActiveWeekReader}, in the same snapshot as the rest of the week.
 */
@Component
@Transactional(readOnly = true)
class MakeupHoursLoader {

    private final WeekService weeks;
    private final StudentRepository students;

    MakeupHoursLoader(WeekService weeks, StudentRepository students) {
        this.weeks = weeks;
        this.students = students;
    }

    /**
     * The spare hours of a teacher and some of the students.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param studentIds the students; must not be {@code null}
     * @return the hours as they are stored; a student's window may lie outside the teacher's
     *         hours if those changed since, and then has no effect
     * @throws NullPointerException if an argument is {@code null}
     */
    MakeupHours load(Long teacherId, Set<Long> studentIds) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentIds, "studentIds");
        Map<Long, List<WeekWindow>> byStudent = students
                .findByTeacherIdAndIdIn(teacherId, studentIds).stream()
                .collect(Collectors.toMap(Student::getId,
                        student -> windows(student.getMakeupWindows())));
        return new MakeupHours(windows(weeks.spareHours(teacherId)), byStudent);
    }

    private static List<WeekWindow> windows(List<WeeklyInterval> intervals) {
        return intervals.stream().map(ScheduleProblemLoader::window).toList();
    }
}
