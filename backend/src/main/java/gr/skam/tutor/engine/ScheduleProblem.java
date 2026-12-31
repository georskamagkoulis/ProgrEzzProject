package gr.skam.tutor.engine;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Everything the engine needs to build one teacher's weekly timetable. Immutable.
 *
 * <p>The application checks the data before building a problem (the readiness report); the
 * checks here are the engine's own guard, so that bad input fails loudly instead of giving a
 * wrong timetable.
 *
 * @param offeredHours the hours the teacher offers students (working minus blocked hours);
 *                     lessons are placed only inside them
 * @param lessonMinutesByGroupSize lesson length in minutes by number of students: element 0 for
 *                                 one student, element 1 for two, and so on; its size is the
 *                                 largest group the engine may form
 * @param learners the students, each with a different id
 * @param travel travel minutes between regions; must know every pair of the students' regions
 *               and the school's
 * @param school the tutoring school, part of the teacher's route; empty for a teacher without
 *               one
 * @param adjustments the teacher's locked lessons and forbidden times; {@link Adjustments#NONE}
 *                    for none
 * @param wishes what the teacher would like of the timetable, in any order; empty for none
 */
public record ScheduleProblem(List<WeekWindow> offeredHours,
        List<Integer> lessonMinutesByGroupSize, List<Learner> learners, TravelMatrix travel,
        Optional<School> school, Adjustments adjustments, List<TeacherWish> wishes) {

    /**
     * Checks the problem as it is created and keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a component or a list element is {@code null}
     * @throws IllegalArgumentException if there are no lesson lengths, a length is not a
     *         positive number of whole slots, two students share an id, or a travel time
     *         between two of the students' and the school's regions is missing, or the school's
     *         hours overlap the hours offered to students
     */
    public ScheduleProblem {
        offeredHours = List.copyOf(offeredHours);
        lessonMinutesByGroupSize = List.copyOf(lessonMinutesByGroupSize);
        learners = List.copyOf(learners);
        Objects.requireNonNull(travel, "travel");
        Objects.requireNonNull(school, "school");
        Objects.requireNonNull(adjustments, "adjustments");
        wishes = List.copyOf(wishes);
        checkLessonLengths(lessonMinutesByGroupSize);
        checkLearners(learners, travel, school);
        checkSchoolOutsideOffered(offeredHours, school);
    }

    /**
     * Creates a problem with no locked lessons, no forbidden times and no wishes.
     *
     * @param offeredHours see the record
     * @param lessonMinutesByGroupSize see the record
     * @param learners see the record
     * @param travel see the record
     * @param school see the record
     * @throws NullPointerException if an argument or a list element is {@code null}
     * @throws IllegalArgumentException as the canonical constructor
     */
    public ScheduleProblem(List<WeekWindow> offeredHours, List<Integer> lessonMinutesByGroupSize,
            List<Learner> learners, TravelMatrix travel, Optional<School> school) {
        this(offeredHours, lessonMinutesByGroupSize, learners, travel, school, Adjustments.NONE,
                List.of());
    }

    /**
     * Creates a problem for a teacher without a tutoring school.
     *
     * @param offeredHours see the record
     * @param lessonMinutesByGroupSize see the record
     * @param learners see the record
     * @param travel see the record
     * @throws NullPointerException if an argument or a list element is {@code null}
     * @throws IllegalArgumentException as the canonical constructor
     */
    public ScheduleProblem(List<WeekWindow> offeredHours, List<Integer> lessonMinutesByGroupSize,
            List<Learner> learners, TravelMatrix travel) {
        this(offeredHours, lessonMinutesByGroupSize, learners, travel, Optional.empty());
    }

    /**
     * The same problem with these adjustments, in place of any before.
     *
     * @param adjustments the locked lessons and forbidden times
     * @return a new problem
     * @throws NullPointerException if {@code adjustments} is {@code null}
     */
    public ScheduleProblem withAdjustments(Adjustments adjustments) {
        return new ScheduleProblem(offeredHours, lessonMinutesByGroupSize, learners, travel,
                school, adjustments, wishes);
    }

    /**
     * The same problem with these wishes, in place of any before.
     *
     * @param wishes what the teacher would like
     * @return a new problem
     * @throws NullPointerException if {@code wishes} is or holds {@code null}
     */
    public ScheduleProblem withWishes(List<TeacherWish> wishes) {
        return new ScheduleProblem(offeredHours, lessonMinutesByGroupSize, learners, travel,
                school, adjustments, wishes);
    }

    /**
     * Returns the largest number of students in one lesson.
     *
     * @return at least 1
     */
    int maxGroupSize() {
        return lessonMinutesByGroupSize.size();
    }

    /**
     * Returns the length of a lesson for a number of students.
     *
     * @param groupSize the number of students, from 1 to {@link #maxGroupSize()}
     * @return the length in minutes, a whole number of slots
     * @throws IllegalArgumentException if {@code groupSize} is out of range
     */
    int lessonMinutes(int groupSize) {
        if (groupSize < 1 || groupSize > maxGroupSize()) {
            throw new IllegalArgumentException("no lesson length for " + groupSize
                    + " students");
        }
        return lessonMinutesByGroupSize.get(groupSize - 1);
    }

    private static void checkLessonLengths(List<Integer> minutesBySize) {
        if (minutesBySize.isEmpty()) {
            throw new IllegalArgumentException("at least one lesson length is required");
        }
        for (int minutes : minutesBySize) {
            if (minutes <= 0 || minutes % WeekWindow.SLOT_MINUTES != 0) {
                throw new IllegalArgumentException("lesson length must be a positive multiple "
                        + "of " + WeekWindow.SLOT_MINUTES + " minutes: " + minutes);
            }
        }
    }

    private static void checkLearners(List<Learner> learners, TravelMatrix travel,
            Optional<School> school) {
        Set<Long> ids = new HashSet<>();
        Set<Long> regions = new HashSet<>();
        for (Learner learner : learners) {
            if (!ids.add(learner.id())) {
                throw new IllegalArgumentException("two students with id " + learner.id());
            }
            regions.add(learner.regionId());
        }
        school.ifPresent(found -> regions.add(found.regionId()));
        for (long region : regions) {
            for (long other : regions) {
                if (!travel.knows(region, other)) {
                    throw new IllegalArgumentException("missing travel time between regions "
                            + region + " and " + other);
                }
            }
        }
    }

    /** Lessons are placed only in offered hours, so a lesson can never cover the school. */
    private static void checkSchoolOutsideOffered(List<WeekWindow> offered,
            Optional<School> school) {
        school.ifPresent(found -> found.hours().forEach(hour -> offered.forEach(window -> {
            if (School.overlap(hour, window)) {
                throw new IllegalArgumentException("school hours " + hour
                        + " overlap offered hours " + window);
            }
        })));
    }
}
