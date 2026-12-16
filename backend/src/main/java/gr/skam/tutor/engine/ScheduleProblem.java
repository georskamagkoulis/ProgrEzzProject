package gr.skam.tutor.engine;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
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
 */
public record ScheduleProblem(List<WeekWindow> offeredHours,
        List<Integer> lessonMinutesByGroupSize, List<Learner> learners, TravelMatrix travel) {

    /**
     * Checks the problem as it is created and keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a component or a list element is {@code null}
     * @throws IllegalArgumentException if there are no lesson lengths, a length is not a
     *         positive number of whole slots, two students share an id, or a travel time
     *         between two students' regions is missing
     */
    public ScheduleProblem {
        offeredHours = List.copyOf(offeredHours);
        lessonMinutesByGroupSize = List.copyOf(lessonMinutesByGroupSize);
        learners = List.copyOf(learners);
        Objects.requireNonNull(travel, "travel");
        checkLessonLengths(lessonMinutesByGroupSize);
        checkLearners(learners, travel);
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

    private static void checkLearners(List<Learner> learners, TravelMatrix travel) {
        Set<Long> ids = new HashSet<>();
        Set<Long> regions = new HashSet<>();
        for (Learner learner : learners) {
            if (!ids.add(learner.id())) {
                throw new IllegalArgumentException("two students with id " + learner.id());
            }
            regions.add(learner.regionId());
        }
        for (long region : regions) {
            for (long other : regions) {
                if (!travel.knows(region, other)) {
                    throw new IllegalArgumentException("missing travel time between regions "
                            + region + " and " + other);
                }
            }
        }
    }
}
