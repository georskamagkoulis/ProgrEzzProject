package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.DurationInput;
import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.entity.ForbiddenWindow;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.LockedLesson;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.repository.ForbiddenWindowRepository;
import gr.skam.tutor.repository.LockedLessonRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.boot.test.context.TestComponent;

/**
 * Stores locked lessons and forbidden times straight through the repositories, bypassing the
 * assistant's rules, and changes data under existing locks.
 */
@TestComponent
class AdjustmentFixtures {

    private final TeacherRepository teachers;
    private final LockedLessonRepository locks;
    private final ForbiddenWindowRepository forbidden;
    private final LessonSetupService lessons;

    AdjustmentFixtures(TeacherRepository teachers, LockedLessonRepository locks,
            ForbiddenWindowRepository forbidden, LessonSetupService lessons) {
        this.teachers = teachers;
        this.locks = locks;
        this.forbidden = forbidden;
        this.lessons = lessons;
    }

    /**
     * A lesson alone lasts 30 minutes from now on, not 60 (90 for two, as before): a lock of
     * an hour alone no longer fits, and the data stays ready.
     */
    void shortenLessonsAlone(Long teacherId) {
        lessons.replaceDurations(teacherId, new DurationsInput(List.of(
                new DurationInput(1, 30), new DurationInput(2, 90))));
    }

    private Teacher teacher(Long teacherId) {
        return teachers.findById(teacherId).orElseThrow();
    }

    /** Forbids a time to a student for a subject. */
    void forbid(Long teacherId, Long studentId, Long subjectId, WeeklyInterval time) {
        forbidden.save(new ForbiddenWindow(teacher(teacherId), studentId, subjectId, time));
    }

    /** Locks a lesson of one student, at their home. */
    void lockAlone(Long teacherId, Long subjectId, WeeklyInterval time, LessonHome home) {
        lock(teacherId, subjectId, time, home, List.of(home.hostStudentId()));
    }

    /** Locks a lesson of these students, the host among them. */
    void lock(Long teacherId, Long subjectId, WeeklyInterval time, LessonHome home,
            List<Long> studentIds) {
        locks.save(new LockedLesson(teacher(teacherId), subjectId, time, home, studentIds));
    }

    /** Counts a change of the adjustments, as the assistant will. */
    void changeAdjustments(Long teacherId) {
        Teacher teacher = teacher(teacherId);
        teacher.adjustmentsChanged();
        teachers.save(teacher);
    }

    /** Reads how many times the teacher's adjustments changed. */
    int versionOf(Long teacherId) {
        return teacher(teacherId).getAdjustmentsVersion();
    }

    /** Deletes the teacher with this email, and with them every row they own, if there is one. */
    void deleteTeacher(String email) {
        teachers.findByEmail(email).ifPresent(teachers::delete);
    }

    List<LockedLesson> locksOf(Long teacherId) {
        return locks.findByTeacherIdOrderById(teacherId);
    }

    List<ForbiddenWindow> forbiddenOf(Long teacherId) {
        return forbidden.findByTeacherIdOrderById(teacherId);
    }
}
