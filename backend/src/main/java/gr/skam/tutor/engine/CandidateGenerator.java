package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Lists every lesson that could take place, before the solver chooses among them.
 *
 * <p>A candidate is a subject, a cohort, a start time, a group size and a host region such
 * that enough students could attend: they take the subject, are in the same cohort, accept a
 * group when the size is above 1, and have a preference that holds the whole lesson, which in
 * turn lies inside the teacher's offered hours. Lessons start only on the hour or the half
 * hour, so a 90-minute preference from 16:00 holds a 60-minute lesson at two start times.
 * Lengths and ends still count in 15-minute slots: a 90-minute lesson from 16:30 ends 18:00.
 *
 * <p>Doing this in plain Java keeps the solver's model small and easy to test: the solver only
 * sees lessons that could really happen. The list is sorted, so the same problem always gives
 * the same list, and the solver, with a fixed seed, the same timetable.
 */
final class CandidateGenerator {

    // Two 15-minute slots: starts on :00 and :30 only. Slot 0 is Monday 00:00, so a start is on
    // the hour or half hour exactly when its slot is a multiple of this.
    private static final int SLOTS_PER_START = 2;

    private static final Comparator<Candidate> ORDER = Comparator
            .comparingLong(Candidate::subjectId)
            .thenComparing(Candidate::cohort)
            .thenComparingInt(Candidate::startSlot)
            .thenComparingInt(Candidate::groupSize)
            .thenComparingLong(Candidate::regionId);

    private CandidateGenerator() {
        // Static helper only.
    }

    /**
     * Lists the candidate lessons of a problem.
     *
     * @param problem the problem, already checked by its own constructor; a student with no
     *                course or no preference inside the offered hours simply adds nothing
     * @return the candidates, sorted by subject, cohort, start, group size and region; empty if
     *         no student's preference holds a lesson inside the offered hours
     */
    static List<Candidate> generate(ScheduleProblem problem) {
        BitSet offered = new BitSet();
        problem.offeredHours().forEach(window -> offered.set(window.startSlot(),
                window.endSlot()));
        List<Candidate> all = new ArrayList<>();
        takersByCourseGroup(problem).forEach((group, takers) -> {
            int largest = Math.min(problem.maxGroupSize(), takers.size());
            for (int size = 1; size <= largest; size++) {
                List<Learner> eligible = size == 1 ? takers : takers.stream()
                        .filter(learner -> learner.acceptsGroupIn(group.subjectId()))
                        .toList();
                int length = problem.lessonMinutes(size) / WeekWindow.SLOT_MINUTES;
                all.addAll(candidates(group, eligible, size, length, offered));
            }
        });
        all.sort(ORDER);
        return all;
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

    private static List<Candidate> candidates(CourseGroup group, List<Learner> eligible,
            int size, int length, BitSet offered) {
        List<Candidate> found = new ArrayList<>();
        if (eligible.size() < size) {
            return found;
        }
        for (int start : starts(eligible, length, offered)) {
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
                found.add(new Candidate(group.subjectId(), group.cohort(), start, end, size,
                        region, ids));
            }
        }
        return found;
    }

    private static List<Long> regionsOf(List<Learner> learners) {
        return learners.stream()
                .map(Learner::regionId)
                .distinct()
                .sorted()
                .toList();
    }

    /** Every start at which some student's preference holds the lesson inside offered hours. */
    private static SortedSet<Integer> starts(List<Learner> eligible, int length,
            BitSet offered) {
        SortedSet<Integer> starts = new TreeSet<>();
        for (Learner learner : eligible) {
            for (WeekWindow window : learner.preferences()) {
                int first = Math.ceilDiv(window.startSlot(), SLOTS_PER_START) * SLOTS_PER_START;
                for (int start = first; start + length <= window.endSlot();
                        start += SLOTS_PER_START) {
                    // The first slot that is not offered must come at or after the lesson's end.
                    if (offered.nextClearBit(start) >= start + length) {
                        starts.add(start);
                    }
                }
            }
        }
        return starts;
    }

    /** Students who may share a lesson: same subject and same cohort. */
    private record CourseGroup(long subjectId, String cohort) {
    }
}
