package gr.skam.tutor.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.engine.Course;
import gr.skam.tutor.engine.GroupChoice;
import gr.skam.tutor.engine.Learner;
import gr.skam.tutor.engine.RegionTrip;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.engine.School;
import gr.skam.tutor.engine.TravelMatrix;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.Enrollment;
import gr.skam.tutor.entity.LessonDuration;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.TimePreference;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.repository.LessonDurationRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TravelTimeRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads a teacher's data and turns it into the engine's input.
 *
 * <p>The only place where the persistence classes meet the engine's classes: the engine never
 * sees an entity, a name or an email, only ids, grades, regions and times.
 *
 * <p>Students, their subjects and their preferences are read in one read-only transaction;
 * {@link ScheduleInputReader} makes it one consistent snapshot, shared with the readiness
 * check and the names.
 * Their lazy lists are loaded in batches (hibernate.default_batch_fetch_size).
 */
@Component
@Transactional(readOnly = true)
class ScheduleProblemLoader {

    private final WeekService weeks;
    private final LessonDurationRepository durations;
    private final StudentRepository students;
    private final TravelTimeRepository travelTimes;
    private final AdjustmentsLoader adjustments;

    ScheduleProblemLoader(WeekService weeks, LessonDurationRepository durations,
            StudentRepository students, TravelTimeRepository travelTimes,
            AdjustmentsLoader adjustments) {
        this.weeks = weeks;
        this.durations = durations;
        this.students = students;
        this.travelTimes = travelTimes;
        this.adjustments = adjustments;
    }

    /**
     * Builds the engine's input for a teacher.
     *
     * <p>Call it only when {@link ReadinessService#check} reports the teacher ready; otherwise
     * the engine's own checks refuse the data.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the problem, with students in ascending id order, each student's preferences
     *         first choice first, and the teacher's locked lessons and forbidden times
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws IllegalArgumentException if the teacher has no lesson lengths or a travel time
     *         between two students' regions is missing
     * @throws IllegalStateException if the stored lesson lengths skip a group size, or there
     *         are school hours without a school region (the week service never stores that)
     */
    ScheduleProblem load(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        List<WeekWindow> offered = weeks.offeredHours(teacherId).stream()
                .map(ScheduleProblemLoader::window)
                .toList();
        List<Integer> minutesBySize = minutesBySize(
                durations.findByTeacherIdOrderByGroupSizeAsc(teacherId));
        // The repository sorts by name for lists the teacher reads; the engine wants ids.
        List<Learner> learners = students.findByTeacherIdOrderByContactFullNameAsc(teacherId)
                .stream()
                .map(ScheduleProblemLoader::learner)
                .sorted(Comparator.comparingLong(Learner::id))
                .toList();
        TravelMatrix travel = new TravelMatrix(travelTimes.findByTeacherId(teacherId).stream()
                .map(trip -> new RegionTrip(trip.getFromRegionId(), trip.getToRegionId(),
                        trip.getMinutes()))
                .toList());
        return new ScheduleProblem(offered, minutesBySize, learners, travel, school(teacherId),
                adjustments.load(teacherId));
    }

    /** The school, when the teacher has school hours; the region is required with them. */
    private Optional<School> school(Long teacherId) {
        List<WeekWindow> hours = weeks.schoolHours(teacherId).stream()
                .map(ScheduleProblemLoader::window)
                .toList();
        if (hours.isEmpty()) {
            return Optional.empty();
        }
        long regionId = weeks.schoolRegion(teacherId)
                .map(RegionOption::id)
                .orElseThrow(() -> new IllegalStateException(
                        "School hours without a school region for teacher " + teacherId));
        return Optional.of(new School(regionId, hours));
    }

    private static Learner learner(Student student) {
        List<Course> courses = student.getEnrollments().stream()
                .map(ScheduleProblemLoader::course)
                .toList();
        // The entity keeps preferences ordered by priority (@OrderBy), first choice first.
        List<WeekWindow> preferences = student.getPreferences().stream()
                .map(TimePreference::getInterval)
                .map(ScheduleProblemLoader::window)
                .toList();
        return new Learner(student.getId(), student.getGrade().name(),
                student.getGrade().isExamYear(), student.getRegionId(), courses, preferences);
    }

    /**
     * The engine reads a lesson's length by position: element 0 for one student, 1 for two.
     * The lesson setup service only stores sizes 1, 2, 3... without gaps; this guards against
     * rows written some other way, which would otherwise give a pair the length of a trio.
     */
    private static List<Integer> minutesBySize(List<LessonDuration> rules) {
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).getGroupSize() != i + 1) {
                throw new IllegalStateException("lesson lengths must be for 1, 2, 3... students"
                        + " without gaps; found size " + rules.get(i).getGroupSize()
                        + " at position " + (i + 1));
            }
        }
        return rules.stream().map(LessonDuration::getMinutes).toList();
    }

    private static Course course(Enrollment enrollment) {
        // A switch over every constant: a new kind of preference fails to compile until the
        // engine is told what it means.
        GroupChoice grouping = switch (enrollment.getGroupPreference()) {
            case ALONE -> GroupChoice.ALONE;
            case GROUP -> GroupChoice.GROUP;
            case EITHER -> GroupChoice.EITHER;
        };
        return new Course(enrollment.getSubjectId(), enrollment.getLessonsPerWeek(), grouping);
    }

    /** The engine's form of a stored weekly time; shared with {@link AdjustmentsLoader}. */
    static WeekWindow window(WeeklyInterval interval) {
        return new WeekWindow(interval.day(), interval.start(), interval.end());
    }
}
