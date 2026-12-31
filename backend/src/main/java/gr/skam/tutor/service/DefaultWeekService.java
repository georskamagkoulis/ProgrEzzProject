package gr.skam.tutor.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.entity.OfferedHours;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.TeacherTimeWindow;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.entity.WindowKind;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.RegionRepository;
import gr.skam.tutor.repository.TeacherRegionRepository;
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
    private final RegionRepository regions;
    private final TeacherRegionRepository choices;
    private final Validator validator;

    DefaultWeekService(TeacherRepository teachers, TeacherTimeWindowRepository windows,
            RegionRepository regions, TeacherRegionRepository choices,
            Validator validator) {
        this.teachers = teachers;
        this.windows = windows;
        this.regions = regions;
        this.choices = choices;
        this.validator = validator;
    }

    @Override
    public void replaceWeek(Long teacherId, WeekInput input) {
        // Two saves at once (a double tap) would each delete the old week and both add theirs.
        Teachers.lock(teachers, teacherId);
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
        Optional<Long> schoolRegionId = checkedSchoolRegion(problems, teacherId, input);
        problems.throwIfAny();

        windows.deleteByTeacherId(teacherId);
        // The delete cleared the persistence context, so both are fresh managed references.
        // Setting the school loads the teacher (one select); the region is used only for its
        // id, the foreign key, so it is never loaded.
        Teacher teacher = teachers.getReferenceById(teacherId);
        schoolRegionId.map(regions::getReferenceById)
                .ifPresentOrElse(teacher::moveSchoolTo, teacher::leaveSchool);
        save(teacher, WindowKind.WORK, work.values());
        save(teacher, WindowKind.BLOCKED, blocked.values());
        save(teacher, WindowKind.MAKEUP, makeup.values());
    }

    @Override
    @Transactional(readOnly = true)
    public WeekInput week(Long teacherId) {
        Teacher teacher = Teachers.require(teachers, teacherId);
        WindowsByKind week = new WindowsByKind(windows.findInWeekOrder(teacherId));
        return new WeekInput(week.inputs(WindowKind.WORK), week.inputs(WindowKind.BLOCKED),
                week.inputs(WindowKind.MAKEUP),
                teacher.getSchoolRegion().map(Region::getId).orElse(null));
    }

    @Override
    @Transactional(readOnly = true)
    public List<WeeklyInterval> offeredHours(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        WindowsByKind week = new WindowsByKind(windows.findInWeekOrder(teacherId));
        return OfferedHours.compute(week.intervals(WindowKind.WORK),
                week.intervals(WindowKind.BLOCKED));
    }

    @Override
    @Transactional(readOnly = true)
    public List<WeeklyInterval> schoolHours(Long teacherId) {
        return hours(teacherId, WindowKind.BLOCKED);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WeeklyInterval> spareHours(Long teacherId) {
        return hours(teacherId, WindowKind.MAKEUP);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RegionOption> schoolRegion(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return teachers.findById(teacherId)
                .flatMap(Teacher::getSchoolRegion)
                .map(region -> new RegionOption(region.getId(), region.getName()));
    }

    private List<WeeklyInterval> hours(Long teacherId, WindowKind kind) {
        Objects.requireNonNull(teacherId, "teacherId");
        return new WindowsByKind(windows.findInWeekOrder(teacherId)).intervals(kind);
    }

    /** The school's region, required and checked only when there are school hours. */
    private Optional<Long> checkedSchoolRegion(Problems problems, Long teacherId,
            WeekInput input) {
        if (input.blocked().isEmpty()) {
            return Optional.empty();
        }
        Long regionId = input.schoolRegionId();
        if (regionId == null) {
            problems.add("schoolRegionId", ProblemCode.REQUIRED);
        } else if (!choices.existsByTeacherIdAndRegionId(teacherId, regionId)) {
            problems.add("schoolRegionId", ProblemCode.UNKNOWN_REGION);
        }
        return Optional.ofNullable(regionId);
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
}
