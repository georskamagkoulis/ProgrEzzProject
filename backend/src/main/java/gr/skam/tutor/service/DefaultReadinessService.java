package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.PreferenceIssue;
import gr.skam.tutor.dto.ReadinessReport;
import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.RegionPair;
import gr.skam.tutor.entity.OfferedHours;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.TimePreference;
import gr.skam.tutor.entity.TravelTime;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TravelTimeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class DefaultReadinessService implements ReadinessService {

    private final WeekService weeks;
    private final LessonSetupService lessons;
    private final StudentRepository students;
    private final TravelTimeRepository travelTimes;

    DefaultReadinessService(WeekService weeks, LessonSetupService lessons,
            StudentRepository students, TravelTimeRepository travelTimes) {
        this.weeks = weeks;
        this.lessons = lessons;
        this.students = students;
        this.travelTimes = travelTimes;
    }

    @Override
    public ReadinessReport check(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return report(teacherId, students.findByTeacherIdOrderByContactFullNameAsc(teacherId));
    }

    @Override
    public ReadinessReport check(Long teacherId, Set<Long> studentIds) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentIds, "studentIds");
        return report(teacherId, students.findByTeacherIdAndIdIn(teacherId, studentIds));
    }

    private ReadinessReport report(Long teacherId, List<Student> counted) {
        List<WeeklyInterval> offered = weeks.offeredHours(teacherId);
        OptionalInt shortest = lessons.shortestLessonMinutes(teacherId);
        boolean schoolRegionMissing = !weeks.schoolHours(teacherId).isEmpty()
                && weeks.schoolRegion(teacherId).isEmpty();
        return new ReadinessReport(offered.isEmpty(), shortest.isEmpty(), schoolRegionMissing,
                preferenceIssues(counted, offered, shortest),
                missingTravelTimes(teacherId, counted));
    }

    // Students and their preferences are read in batches (hibernate.default_batch_fetch_size),
    // not one query per student.
    private static List<PreferenceIssue> preferenceIssues(List<Student> counted,
            List<WeeklyInterval> offered, OptionalInt shortest) {
        List<PreferenceIssue> issues = new ArrayList<>();
        for (Student student : counted) {
            for (TimePreference preference : student.getPreferences()) {
                WeeklyInterval window = preference.getInterval();
                if (!OfferedHours.covers(offered, window)) {
                    issues.add(issue(student, preference, ProblemCode.OUTSIDE_OFFERED_HOURS));
                } else if (shortest.isPresent()
                        && window.longestLessonMinutes() < shortest.getAsInt()) {
                    issues.add(issue(student, preference, ProblemCode.SHORTER_THAN_LESSON));
                }
            }
        }
        issues.sort(Comparator.comparing(PreferenceIssue::fullName, GreekOrder.names())
                .thenComparingInt(PreferenceIssue::priority));
        return issues;
    }

    private static PreferenceIssue issue(Student student, TimePreference preference,
            ProblemCode reason) {
        return new PreferenceIssue(student.getId(), student.getFullName(),
                preference.getPriority(), preference.getInterval(), reason);
    }

    /**
     * Every pair of regions on the teacher's routes (where students live, and the tutoring
     * school's), minus the pairs the teacher has timed.
     */
    private List<RegionPair> missingTravelTimes(Long teacherId, List<Student> counted) {
        Set<RegionOption> onRoutes = new HashSet<>();
        // Lazy regions are read in batches too, each once however many students live there.
        counted.forEach(student -> onRoutes.add(
                new RegionOption(student.getRegionId(), student.getRegionName())));
        weeks.schoolRegion(teacherId).ifPresent(onRoutes::add);
        List<RegionOption> used = new ArrayList<>(onRoutes);
        used.sort(Comparator.comparing(RegionOption::name, GreekOrder.names()));
        Set<Set<Long>> timed = travelTimes.findByTeacherId(teacherId).stream()
                .map(TravelTime::regionIds)
                .collect(Collectors.toSet());
        List<RegionPair> missing = new ArrayList<>();
        for (int i = 0; i < used.size(); i++) {
            for (int j = i + 1; j < used.size(); j++) {
                RegionOption one = used.get(i);
                RegionOption other = used.get(j);
                if (!timed.contains(Set.of(one.id(), other.id()))) {
                    missing.add(new RegionPair(one.name(), other.name()));
                }
            }
        }
        return missing;
    }
}
