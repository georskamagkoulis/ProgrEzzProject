package gr.skam.tutor.service;

import java.util.List;
import java.util.Objects;

import gr.skam.tutor.dto.AdjustmentList;
import gr.skam.tutor.entity.ForbiddenWindow;
import gr.skam.tutor.entity.LockedLesson;
import gr.skam.tutor.entity.SavedLesson;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.TimetablesChangedException;
import gr.skam.tutor.repository.ForbiddenWindowRepository;
import gr.skam.tutor.repository.LockedLessonRepository;
import gr.skam.tutor.repository.SavedLessonRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores the assistant's changes. Each one locks the teacher's row first, then changes the
 * adjustments and counts the change in the same transaction: a build reads both in one
 * snapshot, so it never sees the new adjustments with the old count, and two changes at once
 * run one after the other.
 */
@Service
@Transactional
class DefaultAssistantService implements AssistantService {

    private final TeacherRepository teachers;
    private final SavedLessonRepository lessons;
    private final LockedLessonRepository locks;
    private final ForbiddenWindowRepository forbidden;
    private final TeacherNames names;

    DefaultAssistantService(TeacherRepository teachers, SavedLessonRepository lessons,
            LockedLessonRepository locks, ForbiddenWindowRepository forbidden,
            TeacherNames names) {
        this.teachers = teachers;
        this.lessons = lessons;
        this.locks = locks;
        this.forbidden = forbidden;
        this.names = names;
    }

    @Override
    public Long lock(Long teacherId, Long lessonId) {
        Teacher teacher = Teachers.lock(teachers, teacherId);
        SavedLesson lesson = lesson(teacherId, lessonId);
        if (!lesson.hasAllItsSeats()) {
            throw new TimetablesChangedException("a student of lesson " + lessonId
                    + " was erased; build the timetable again");
        }
        return locks.findByTeacherIdOrderById(teacherId).stream()
                .filter(lock -> lock.isCopyOf(lesson))
                .findFirst()
                .map(LockedLesson::getId)
                .orElseGet(() -> addLock(teacher, lesson));
    }

    private Long addLock(Teacher teacher, SavedLesson lesson) {
        forbidden.deleteAll(forbidden.findByTeacherIdOrderById(teacher.getId()).stream()
                .filter(window -> window.forbids(lesson))
                .toList());
        teacher.adjustmentsChanged();
        return locks.save(LockedLesson.copyOf(teacher, lesson)).getId();
    }

    @Override
    public void forbid(Long teacherId, Long lessonId) {
        Teacher teacher = Teachers.lock(teachers, teacherId);
        SavedLesson lesson = lesson(teacherId, lessonId);
        List<LockedLesson> broken = locks.findByTeacherIdOrderById(teacherId).stream()
                .filter(lock -> lock.clashesWith(lesson))
                .toList();
        List<ForbiddenWindow> existing = forbidden.findByTeacherIdOrderById(teacherId);
        List<ForbiddenWindow> added = lesson.getStudentIds().stream()
                .filter(studentId -> existing.stream()
                        .noneMatch(window -> window.isSameAs(studentId, lesson)))
                .map(studentId -> new ForbiddenWindow(teacher, studentId,
                        lesson.getSubjectId(), lesson.getInterval()))
                .toList();
        if (!broken.isEmpty() || !added.isEmpty()) {
            locks.deleteAll(broken);
            forbidden.saveAll(added);
            teacher.adjustmentsChanged();
        }
    }

    @Override
    public void unlock(Long teacherId, Long lockId) {
        Teacher teacher = Teachers.lock(teachers, teacherId);
        Objects.requireNonNull(lockId, "lockId");
        LockedLesson lock = locks.findByIdAndTeacherId(lockId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("lock " + lockId));
        locks.delete(lock);
        teacher.adjustmentsChanged();
    }

    @Override
    public void allow(Long teacherId, Long forbiddenId) {
        Teacher teacher = Teachers.lock(teachers, teacherId);
        Objects.requireNonNull(forbiddenId, "forbiddenId");
        ForbiddenWindow window = forbidden.findByIdAndTeacherId(forbiddenId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("forbidden time " + forbiddenId));
        forbidden.delete(window);
        teacher.adjustmentsChanged();
    }

    @Override
    public void clear(Long teacherId) {
        Teacher teacher = Teachers.lock(teachers, teacherId);
        List<LockedLesson> allLocks = locks.findByTeacherIdOrderById(teacherId);
        List<ForbiddenWindow> allForbidden = forbidden.findByTeacherIdOrderById(teacherId);
        if (!allLocks.isEmpty() || !allForbidden.isEmpty()) {
            locks.deleteAll(allLocks);
            forbidden.deleteAll(allForbidden);
            teacher.adjustmentsChanged();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AdjustmentList list(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return AdjustmentViews.list(names.of(teacherId),
                locks.findByTeacherIdOrderById(teacherId),
                forbidden.findByTeacherIdOrderById(teacherId));
    }

    private SavedLesson lesson(Long teacherId, Long lessonId) {
        Objects.requireNonNull(lessonId, "lessonId");
        return lessons.findByIdAndTimetableTeacherId(lessonId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("lesson " + lessonId));
    }
}
