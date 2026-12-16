package gr.skam.tutor.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.entity.OfferedHours;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.TeacherTimeWindow;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.entity.WindowKind;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.TeacherRepository;
import gr.skam.tutor.repository.TeacherTimeWindowRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultWeekService implements WeekService {

    private final TeacherRepository teachers;
    private final TeacherTimeWindowRepository windows;
    private final Validator validator;

    DefaultWeekService(TeacherRepository teachers, TeacherTimeWindowRepository windows,
            Validator validator) {
        this.teachers = teachers;
        this.windows = windows;
        this.validator = validator;
    }

    @Override
    public void replaceWeek(Long teacherId, WeekInput input) {
        Teachers.require(teachers, teacherId);
        Problems problems = new Problems();
        problems.validate(validator, input);
        Map<Integer, WeeklyInterval> work = problems.intervals("work", input.work());
        Map<Integer, WeeklyInterval> blocked = problems.intervals("blocked", input.blocked());
        Map<Integer, WeeklyInterval> makeup = problems.intervals("makeup", input.makeup());
        problems.flagOverlaps("work", work);
        problems.flagOverlaps("blocked", blocked);
        problems.flagOverlaps("makeup", makeup);
        flagMakeupOverlaps(problems, makeup, work.values(), ProblemCode.MAKEUP_OVERLAPS_WORK);
        flagMakeupOverlaps(problems, makeup, blocked.values(),
                ProblemCode.MAKEUP_OVERLAPS_BLOCKED);
        problems.throwIfAny();

        windows.deleteByTeacherId(teacherId);
        // The delete cleared the persistence context; a reference needs no extra query.
        Teacher teacher = teachers.getReferenceById(teacherId);
        save(teacher, WindowKind.WORK, work.values());
        save(teacher, WindowKind.BLOCKED, blocked.values());
        save(teacher, WindowKind.MAKEUP, makeup.values());
    }

    @Override
    @Transactional(readOnly = true)
    public List<WeeklyInterval> offeredHours(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        List<TeacherTimeWindow> week = windows.findInWeekOrder(teacherId);
        return OfferedHours.compute(ofKind(week, WindowKind.WORK),
                ofKind(week, WindowKind.BLOCKED));
    }

    private static void flagMakeupOverlaps(Problems problems, Map<Integer, WeeklyInterval> makeup,
            Collection<WeeklyInterval> others, ProblemCode code) {
        makeup.forEach((index, spare) -> {
            if (others.stream().anyMatch(spare::overlaps)) {
                problems.add("makeup[" + index + "]", code);
            }
        });
    }

    private void save(Teacher teacher, WindowKind kind, Collection<WeeklyInterval> intervals) {
        windows.saveAll(intervals.stream()
                .map(interval -> new TeacherTimeWindow(teacher, kind, interval))
                .toList());
    }

    private static List<WeeklyInterval> ofKind(List<TeacherTimeWindow> week, WindowKind kind) {
        return week.stream()
                .filter(window -> window.getKind() == kind)
                .map(TeacherTimeWindow::getInterval)
                .toList();
    }
}
