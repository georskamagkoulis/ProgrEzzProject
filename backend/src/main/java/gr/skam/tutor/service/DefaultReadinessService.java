package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;

import gr.skam.tutor.dto.PreferenceIssue;
import gr.skam.tutor.dto.ReadinessReport;
import gr.skam.tutor.dto.RegionPair;
import gr.skam.tutor.entity.OfferedHours;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.TimePreference;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.ActiveTimetableRepository;
import gr.skam.tutor.repository.StudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class DefaultReadinessService implements ReadinessService {

    private final WeekService weeks;
    private final LessonSetupService lessons;
    private final StudentRepository students;
    private final TravelGaps travelGaps;
    private final ActiveTimetableRepository activeTimetables;

    DefaultReadinessService(WeekService weeks, LessonSetupService lessons,
            StudentRepository students, TravelGaps travelGaps,
            ActiveTimetableRepository activeTimetables) {
        this.weeks = weeks;
        this.lessons = lessons;
        this.students = students;
        this.travelGaps = travelGaps;
        this.activeTimetables = activeTimetables;
    }

    @Override
    public ReadinessReport check(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        List<Student> counted = students.findByTeacherIdOrderByContactFullNameAsc(teacherId);
        return report(teacherId, counted, travelGaps.forBuild(teacherId, counted));
    }

    @Override
    public ReadinessReport check(Long teacherId, Set<Long> studentIds) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentIds, "studentIds");
        List<Student> counted = students.findByTeacherIdAndIdIn(teacherId, studentIds);
        return report(teacherId, counted, travelGaps.forWeek(teacherId, counted));
    }

    @Override
    public ReadinessReport checkActiveTimetable(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        if (activeTimetables.findById(teacherId).isEmpty()) {
            throw new ResourceNotFoundException("active timetable of " + teacherId);
        }
        return check(teacherId, activeTimetables.findStudentIds(teacherId));
    }

    private ReadinessReport report(Long teacherId, List<Student> counted,
            List<RegionPair> missingTravelTimes) {
        List<WeeklyInterval> offered = weeks.offeredHours(teacherId);
        OptionalInt shortest = lessons.shortestLessonMinutes(teacherId);
        boolean schoolRegionMissing = !weeks.schoolHours(teacherId).isEmpty()
                && weeks.schoolRegion(teacherId).isEmpty();
        return new ReadinessReport(offered.isEmpty(), shortest.isEmpty(), schoolRegionMissing,
                travelGaps.regionsMissing(teacherId),
                preferenceIssues(counted, offered, shortest),
                missingTravelTimes);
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
}
