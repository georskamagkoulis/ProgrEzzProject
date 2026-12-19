package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.entity.OfferedHours;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.Subject;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.RegionRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.SubjectRepository;
import org.springframework.stereotype.Component;

/**
 * Checks a student's data against what is already stored: the teacher's other students,
 * subjects, offered and spare hours and lesson lengths, and the region list.
 *
 * <p>Kept apart from {@link DefaultStudentService} so that the service only orchestrates:
 * validate, check, save. Runs inside the caller's transaction.
 */
@Component
class StudentChecks {

    private final StudentRepository students;
    private final SubjectRepository subjects;
    private final RegionRepository regions;
    private final WeekService weeks;
    private final LessonSetupService lessons;

    StudentChecks(StudentRepository students, SubjectRepository subjects,
            RegionRepository regions, WeekService weeks, LessonSetupService lessons) {
        this.students = students;
        this.subjects = subjects;
        this.regions = regions;
        this.weeks = weeks;
        this.lessons = lessons;
    }

    /**
     * Everything a valid student is built from, already looked up.
     *
     * @param region the student's region
     * @param subjects one subject per enrollment, in the same order as the enrollments
     * @param preferences the preferred windows, first choice first
     * @param makeup the windows for lessons made up, in the order given
     */
    record Resolved(Region region, List<Subject> subjects, List<WeeklyInterval> preferences,
            List<WeeklyInterval> makeup) {
    }

    /**
     * Checks the student against the stored data and looks up what the student refers to.
     *
     * @param problems the problems found so far, such as Bean Validation results; this method
     *        adds its own and throws if there are any
     * @return the resolved data; complete, because it is returned only when nothing is wrong
     * @throws InvalidScheduleDataException with every problem found, including earlier ones
     */
    Resolved resolve(Problems problems, Long teacherId, StudentInput input) {
        checkEmail(problems, teacherId, input.email());
        Optional<Region> region = checkRegion(problems, input.regionId());
        List<Subject> resolved = checkSubjects(problems, teacherId, input.enrollments());
        Map<Integer, WeeklyInterval> preferences =
                problems.intervals("preferences", input.preferences());
        problems.flagOverlaps("preferences", preferences);
        Map<Integer, WeeklyInterval> makeup = problems.intervals("makeup", input.makeup());
        problems.flagOverlaps("makeup", makeup);
        OptionalInt shortest = lessons.shortestLessonMinutes(teacherId);
        checkFit(problems, preferences, shortest, new Allowed("preferences",
                weeks.offeredHours(teacherId), ProblemCode.OUTSIDE_OFFERED_HOURS));
        checkFit(problems, makeup, shortest, new Allowed("makeup",
                weeks.spareHours(teacherId), ProblemCode.OUTSIDE_SPARE_HOURS));
        problems.throwIfAny();
        return new Resolved(region.orElseThrow(), resolved, List.copyOf(preferences.values()),
                List.copyOf(makeup.values()));
    }

    private void checkEmail(Problems problems, Long teacherId, String email) {
        if (email != null && !email.isBlank()
                && students.existsByTeacherIdAndContactEmail(teacherId, Emails.normalize(email))) {
            problems.add("email", ProblemCode.DUPLICATE);
        }
    }

    private Optional<Region> checkRegion(Problems problems, Long regionId) {
        if (regionId == null) {
            return Optional.empty();
        }
        Optional<Region> region = regions.findById(regionId);
        if (region.isEmpty()) {
            problems.add("regionId", ProblemCode.UNKNOWN_REGION);
        }
        return region;
    }

    /** Resolves each enrollment's subject, in list order; records unknown and repeated ones. */
    private List<Subject> checkSubjects(Problems problems, Long teacherId,
            List<EnrollmentInput> enrollments) {
        // Another teacher's subject is simply not in this map, so it is reported as unknown.
        Map<Long, Subject> ownSubjects = subjects.findByTeacherIdOrderByNameAsc(teacherId)
                .stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
        Set<Long> seen = new HashSet<>();
        List<Subject> resolved = new ArrayList<>();
        for (int i = 0; i < enrollments.size(); i++) {
            EnrollmentInput enrollment = enrollments.get(i);
            if (enrollment == null || enrollment.subjectId() == null) {
                continue;
            }
            String field = "enrollments[" + i + "].subjectId";
            Subject subject = ownSubjects.get(enrollment.subjectId());
            if (subject == null) {
                problems.add(field, ProblemCode.UNKNOWN_SUBJECT);
            } else if (!seen.add(subject.getId())) {
                problems.add(field, ProblemCode.DUPLICATE);
            } else {
                resolved.add(subject);
            }
        }
        return resolved;
    }

    /** The teacher's hours a list of windows must lie in, and the problem when one does not. */
    private record Allowed(String listName, List<WeeklyInterval> hours, ProblemCode outside) {
    }

    /**
     * Each window must lie inside the allowed hours and fit the shortest lesson. Before the
     * teacher sets lesson lengths only the hours are checked; {@link ReadinessService} reports
     * the missing lengths, and later any preference that turns out too short.
     */
    private static void checkFit(Problems problems, Map<Integer, WeeklyInterval> windows,
            OptionalInt shortest, Allowed allowed) {
        // Spare hours are stored as the teacher typed them, so two may touch; compute joins
        // them, as covers expects.
        List<WeeklyInterval> joined = OfferedHours.compute(allowed.hours(), List.of());
        windows.forEach((index, window) -> {
            String field = allowed.listName() + "[" + index + "]";
            if (!OfferedHours.covers(joined, window)) {
                problems.add(field, allowed.outside());
            } else if (shortest.isPresent() && window.minutes() < shortest.getAsInt()) {
                problems.add(field, ProblemCode.SHORTER_THAN_LESSON);
            }
        });
    }
}
