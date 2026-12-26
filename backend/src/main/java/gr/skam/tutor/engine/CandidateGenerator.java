package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Lists the lessons that could take place, before the solver chooses among them.
 *
 * <p>A candidate is a subject, a cohort, a start time, a group size and a host region such
 * that enough students could attend: they take the subject, are in the same cohort, accept a
 * group when the size is above 1, and have a preference that holds the whole lesson, which in
 * turn lies inside the teacher's offered hours. Lessons start only on the hour or the half
 * hour, so a 90-minute preference from 16:00 holds a 60-minute lesson at two start times; in a
 * week with too many options, mostly on the hour ({@link LessonStarts}).
 * Lengths and ends still count in 15-minute slots: a 90-minute lesson from 16:30 ends 18:00.
 *
 * <p>Doing this in plain Java keeps the solver's model small and easy to test: the solver only
 * sees lessons that could really happen. The list is sorted, so the same problem always gives
 * the same list, and the solver, with a fixed seed, the same timetable.
 */
final class CandidateGenerator {

    private static final Comparator<Candidate> ORDER = Comparator
            .comparingLong(Candidate::subjectId)
            .thenComparing(Candidate::cohort)
            .thenComparingInt(Candidate::startSlot)
            .thenComparingInt(Candidate::groupSize)
            .thenComparingLong(Candidate::regionId);

    private final ScheduleProblem problem;
    private final LessonStarts lessonStarts;
    private final BitSet offered = new BitSet();
    private final List<Candidate> all = new ArrayList<>();
    // How many more variables the candidates may need; below 0, there are too many.
    private long room;

    private CandidateGenerator(ScheduleProblem problem, LessonStarts lessonStarts, long limit) {
        this.problem = problem;
        this.lessonStarts = lessonStarts;
        this.room = limit;
        problem.offeredHours().forEach(window -> offered.set(window.startSlot(),
                window.endSlot()));
    }

    /**
     * Lists the candidate lessons of a problem.
     *
     * @param problem the problem, already checked by its own constructor; a student with no
     *                course or no preference inside the offered hours simply adds nothing
     * @param starts at which times lessons may start
     * @param limit how many variables the candidates and their seats may need; the list stops
     *              growing there, so that it cannot itself fill the memory
     * @return the candidates, sorted by subject, cohort, start, group size and region; an empty
     *         list if no student's preference holds a lesson inside the offered hours; no list
     *         if they pass the limit
     */
    static Optional<List<Candidate>> generate(ScheduleProblem problem, LessonStarts starts,
            long limit) {
        CandidateGenerator generator = new CandidateGenerator(problem, starts, limit);
        takersByCourseGroup(problem).forEach(generator::addLessonsOf);
        if (generator.room < 0) {
            return Optional.empty();
        }
        generator.all.sort(ORDER);
        return Optional.of(generator.all);
    }

    private void addLessonsOf(CourseGroup group, List<Learner> takers) {
        int largest = Math.min(problem.maxGroupSize(), takers.size());
        for (int size = 1; size <= largest; size++) {
            List<Learner> eligible = size == 1 ? takers : takers.stream()
                    .filter(learner -> learner.acceptsGroupIn(group.subjectId()))
                    .toList();
            if (eligible.size() >= size) {
                addLessons(group, eligible, size);
            }
        }
    }

    /** Students taking each subject, split by cohort, each list in ascending id order. */
    private static Map<CourseGroup, List<Learner>> takersByCourseGroup(ScheduleProblem problem) {
        Map<CourseGroup, List<Learner>> takers = new LinkedHashMap<>();
        problem.learners().stream()
                .sorted(Comparator.comparingLong(Learner::id))
                .forEach(learner -> learner.courses().forEach(course -> takers
                        .computeIfAbsent(new CourseGroup(course.subjectId(), learner.cohort()),
                                group -> new ArrayList<>())
                        .add(learner)));
        return takers;
    }

    private void addLessons(CourseGroup group, List<Learner> eligible, int size) {
        int length = problem.lessonMinutes(size) / WeekWindow.SLOT_MINUTES;
        for (int start : starts(group.subjectId(), eligible, length)) {
            int end = start + length;
            List<Learner> fitting = eligible.stream()
                    .filter(learner -> learner.rankOf(start, end).isPresent())
                    .toList();
            if (fitting.size() < size) {
                continue;
            }
            for (long region : regionsOf(fitting)) {
                // Alone, the student is the host, so only students of the host region fit.
                // In a group the others come to the host, so every fitting student may join.
                List<Long> ids = fitting.stream()
                        .filter(learner -> size > 1 || learner.regionId() == region)
                        .map(Learner::id)
                        .toList();
                add(new Candidate(group.subjectId(), group.cohort(), start, end, size, region,
                        ids));
            }
        }
    }

    /** Adds the candidate while there is room; past the limit the list is useless anyway. */
    private void add(Candidate candidate) {
        room -= ModelSize.ofLesson(candidate);
        if (room >= 0) {
            all.add(candidate);
        }
    }

    private static List<Long> regionsOf(List<Learner> learners) {
        return learners.stream()
                .map(Learner::regionId)
                .distinct()
                .sorted()
                .toList();
    }

    /** Every allowed start at which some student's preference holds the lesson. */
    private SortedSet<Integer> starts(long subjectId, List<Learner> eligible, int length) {
        SortedSet<Integer> starts = new TreeSet<>();
        for (Learner learner : eligible) {
            List<ForbiddenTime> forbidden = problem.adjustments().forbidden().stream()
                    .filter(rule -> rule.learnerId() == learner.id())
                    .toList();
            for (WeekWindow window : learner.preferences()) {
                List<Integer> held = startsIn(window, length);
                boolean anyOnTheHour = held.stream()
                        .filter(LessonStarts::onTheHour)
                        .anyMatch(start -> forbidden.stream().noneMatch(rule ->
                                rule.forbids(subjectId, start, start + length)));
                // With none on the hour the student can use, the half hours stay: otherwise
                // the preference would silently hold no lesson.
                held.stream()
                        .filter(start -> !anyOnTheHour || lessonStarts.allow(start))
                        .forEach(starts::add);
            }
        }
        return starts;
    }

    /** Every start on :00 or :30 at which a preference holds the lesson in offered hours. */
    private List<Integer> startsIn(WeekWindow window, int length) {
        List<Integer> found = new ArrayList<>();
        int step = WeekWindow.SLOTS_PER_START;
        int first = Math.ceilDiv(window.startSlot(), step) * step;
        for (int start = first; start + length <= window.endSlot(); start += step) {
            // The first slot that is not offered must come at or after the lesson's end.
            if (offered.nextClearBit(start) >= start + length) {
                found.add(start);
            }
        }
        return found;
    }

    /** Students who may share a lesson: same subject and same cohort. */
    private record CourseGroup(long subjectId, String cohort) {
    }
}
