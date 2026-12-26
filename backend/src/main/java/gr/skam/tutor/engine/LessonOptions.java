package gr.skam.tutor.engine;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The candidate lessons a build works with: all of them if the solver's model stays within the
 * limit, otherwise mostly those that start on the hour.
 *
 * @param candidates the lessons, in the generator's order
 * @param complete whether no lesson was left out to keep the model small
 */
record LessonOptions(List<Candidate> candidates, boolean complete) {

    LessonOptions {
        candidates = List.copyOf(candidates);
    }

    /**
     * Chooses the candidates of a problem; the same arguments always give the same ones.
     *
     * <p>Lessons on the hour come with the times of the locked lessons, and of the earlier
     * timetables if there is room: students may have been added since those were built, and
     * without their times no alternative might place as many lessons.
     *
     * @param earlier the timetables an alternative must differ from; empty for a new build
     * @param limit the largest model allowed, in variables ({@link ModelSize})
     * @throws TooManyOptionsException if even the lessons on the hour are too many
     */
    static LessonOptions within(ScheduleProblem problem, List<Schedule> earlier, long limit) {
        List<PlacedLesson> locked = problem.adjustments().locked().stream()
                .map(LessonLock::lesson)
                .toList();
        Stream<PlacedLesson> placed = earlier.stream().flatMap(found -> found.lessons().stream());
        List<LessonStarts> attempts = List.of(LessonStarts.ALL,
                LessonStarts.onTheHourAnd(startsOf(Stream.concat(locked.stream(), placed))),
                LessonStarts.onTheHourAnd(startsOf(locked.stream())));
        for (LessonStarts starts : attempts) {
            Optional<List<Candidate>> found = CandidateGenerator.generate(problem, starts, limit)
                    .filter(all -> ModelSize.of(all, problem.travel()) <= limit);
            if (found.isPresent()) {
                return new LessonOptions(found.get(), starts.halfHours());
            }
        }
        throw new TooManyOptionsException(problem.learners().size(), limit);
    }

    private static Set<Integer> startsOf(Stream<PlacedLesson> lessons) {
        return lessons.map(lesson -> lesson.time().startSlot()).collect(Collectors.toSet());
    }
}
