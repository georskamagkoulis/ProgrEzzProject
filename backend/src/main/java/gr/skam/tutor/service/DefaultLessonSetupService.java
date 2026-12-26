package gr.skam.tutor.service;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;

import gr.skam.tutor.dto.DurationInput;
import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.SubjectOption;
import gr.skam.tutor.entity.LessonDuration;
import gr.skam.tutor.entity.Subject;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.SubjectInUseException;
import gr.skam.tutor.repository.LessonDurationRepository;
import gr.skam.tutor.repository.SubjectRepository;
import gr.skam.tutor.repository.TeacherRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultLessonSetupService implements LessonSetupService {

    /** Far above a real teacher's, so that only someone flooding the application meets it. */
    private static final int MAX_SUBJECTS = 30;

    private final TeacherRepository teachers;
    private final LessonDurationRepository durationRules;
    private final SubjectRepository subjectRepository;
    private final Validator validator;

    DefaultLessonSetupService(TeacherRepository teachers, LessonDurationRepository durationRules,
            SubjectRepository subjectRepository, Validator validator) {
        this.teachers = teachers;
        this.durationRules = durationRules;
        this.subjectRepository = subjectRepository;
        this.validator = validator;
    }

    @Override
    public void replaceDurations(Long teacherId, DurationsInput input) {
        // Two saves at once (a double tap) run one after the other.
        Teachers.lock(teachers, teacherId);
        Problems problems = new Problems();
        problems.validate(validator, input);
        List<DurationInput> rules = input.durations();
        Set<Integer> sizes = new HashSet<>();
        for (int i = 0; i < rules.size(); i++) {
            DurationInput rule = rules.get(i);
            // Missing parts are already reported as REQUIRED by Bean Validation.
            if (rule == null || rule.groupSize() == null || rule.minutes() == null) {
                continue;
            }
            if (rule.minutes() % WeeklyInterval.STEP_MINUTES != 0) {
                problems.add("durations[" + i + "].minutes", ProblemCode.NOT_ON_QUARTER_HOUR);
            }
            if (!sizes.add(rule.groupSize())) {
                problems.add("durations[" + i + "].groupSize", ProblemCode.DUPLICATE);
            }
        }
        if (!sizes.isEmpty() && !runFromOne(sizes)) {
            problems.add("durations", ProblemCode.NOT_CONSECUTIVE_FROM_ONE);
        }
        problems.throwIfAny();

        durationRules.deleteByTeacherId(teacherId);
        Teacher teacher = teachers.getReferenceById(teacherId);
        durationRules.saveAll(rules.stream()
                .map(rule -> new LessonDuration(teacher, rule.groupSize(), rule.minutes()))
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public DurationsInput durations(Long teacherId) {
        Teachers.require(teachers, teacherId);
        return new DurationsInput(
                durationRules.findByTeacherIdOrderByGroupSizeAsc(teacherId).stream()
                        .map(rule -> new DurationInput(rule.getGroupSize(), rule.getMinutes()))
                        .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubjectOption> subjects(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return subjectRepository.findByTeacherIdOrderByNameAsc(teacherId).stream()
                .map(subject -> new SubjectOption(subject.getId(), subject.getName()))
                .sorted(Comparator.comparing(SubjectOption::name, GreekOrder.names()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public OptionalInt shortestLessonMinutes(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return durationRules.findByTeacherIdOrderByGroupSizeAsc(teacherId).stream()
                .mapToInt(LessonDuration::getMinutes)
                .min();
    }

    @Override
    public Long addSubject(Long teacherId, SubjectInput input) {
        // Two subjects at once are counted one after the other.
        Teacher teacher = Teachers.lock(teachers, teacherId);
        Problems problems = new Problems();
        problems.validate(validator, input);
        String name = input.name();
        if (name != null && !name.isEmpty()
                && subjectRepository.existsByTeacherIdAndName(teacherId, name)) {
            problems.add("name", ProblemCode.DUPLICATE);
        }
        if (subjectRepository.countByTeacherId(teacherId) >= MAX_SUBJECTS) {
            problems.add("subjects", ProblemCode.TOO_LONG);
        }
        problems.throwIfAny();

        return subjectRepository.save(new Subject(teacher, name)).getId();
    }

    @Override
    public void deleteSubject(Long teacherId, Long subjectId) {
        Objects.requireNonNull(subjectId, "subjectId");
        // Adding a student takes the same lock. Locking the subject alone would not do: in
        // PostgreSQL an enrollment can still refer to a row locked by Hibernate.
        Teachers.lock(teachers, teacherId);
        Subject subject = subjectRepository.findByIdAndTeacherId(subjectId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("subject " + subjectId));
        long students = subjectRepository.countEnrollments(subjectId);
        if (students > 0) {
            throw new SubjectInUseException(students);
        }
        subjectRepository.delete(subject);
    }

    // True for {1}, {1, 2}, {1, 2, 3}...: no duplicates in a set, so size == max means no gap.
    private static boolean runFromOne(Set<Integer> sizes) {
        return sizes.contains(1) && sizes.stream().mapToInt(Integer::intValue).max().orElse(0)
                == sizes.size();
    }
}
