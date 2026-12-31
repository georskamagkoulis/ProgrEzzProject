package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.RegionPair;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.TravelTime;
import gr.skam.tutor.repository.ActiveTimetableRepository;
import gr.skam.tutor.repository.TeacherRegionRepository;
import gr.skam.tutor.repository.TravelTimeRepository;
import org.springframework.stereotype.Component;

/**
 * Finds the trips between regions that the teacher has not timed yet, for the readiness
 * report: those of a new timetable, or those of a week of the active one. Call it inside
 * the transaction that loaded the students: their regions are lazy.
 */
@Component
class TravelGaps {

    private final WeekService weeks;
    private final TeacherRegionRepository regions;
    private final TravelTimeRepository travelTimes;
    private final ActiveTimetableRepository activeTimetables;

    TravelGaps(WeekService weeks, TeacherRegionRepository regions,
            TravelTimeRepository travelTimes, ActiveTimetableRepository activeTimetables) {
        this.weeks = weeks;
        this.regions = regions;
        this.travelTimes = travelTimes;
        this.activeTimetables = activeTimetables;
    }

    /** Whether the teacher has not chosen any region to work in. */
    boolean regionsMissing(Long teacherId) {
        return !regions.existsByTeacherId(teacherId);
    }

    /**
     * The trips a new timetable needs: between the regions where the counted students live
     * now, and the tutoring school's.
     *
     * @return the missing pairs, in Greek alphabetical order
     */
    List<RegionPair> forBuild(Long teacherId, List<Student> counted) {
        return missing(teacherId, onRoutes(teacherId, counted));
    }

    /**
     * The trips a week of the active timetable needs: also those of the regions its lessons
     * take place in. A saved lesson stays at the home it was built with, so after the teacher
     * moves a student the old region is needed until the next timetable, and the new one only
     * from then on.
     *
     * @return the missing pairs, in Greek alphabetical order
     */
    List<RegionPair> forWeek(Long teacherId, List<Student> counted) {
        Set<RegionOption> onRoutes = onRoutes(teacherId, counted);
        onRoutes.addAll(activeTimetables.findLessonRegions(teacherId));
        return missing(teacherId, onRoutes);
    }

    private Set<RegionOption> onRoutes(Long teacherId, List<Student> counted) {
        Set<RegionOption> onRoutes = new HashSet<>();
        // Lazy regions are read in batches, each once however many students live there.
        counted.forEach(student -> onRoutes.add(
                new RegionOption(student.getRegionId(), student.getRegionName())));
        weeks.schoolRegion(teacherId).ifPresent(onRoutes::add);
        return onRoutes;
    }

    /** Every pair of the regions, minus the pairs the teacher has timed. */
    private List<RegionPair> missing(Long teacherId, Set<RegionOption> onRoutes) {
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
