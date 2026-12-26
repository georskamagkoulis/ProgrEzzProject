package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A timetable made without the solver, for the solver to start from when it found none by
 * itself: the locked lessons, then the largest groups first, each at the first time it fits.
 *
 * <p>It obeys every rule of the model but is far from the best, and the solver tends to stay
 * near where it starts: on ordinary weeks it does better starting from nothing. So this is a
 * second chance only, never the first.
 *
 * <p>Deterministic: the same problem always gives the same timetable. One instance per
 * timetable.
 */
final class SimpleTimetable {

    private static final Comparator<TimetableModel.Option> LARGEST_THEN_EARLIEST = Comparator
            .comparingInt((TimetableModel.Option option) -> -option.candidate().groupSize())
            .thenComparingInt(option -> option.candidate().startSlot());

    /** A place the teacher is at, a lesson or the tutoring school. */
    private record Stop(int startSlot, int endSlot, long regionId) {
    }

    /** A student's subject. */
    private record Taken(long learnerId, long subjectId) {
    }

    /** A student's subject on a day, which has one lesson at most. */
    private record TakenOn(Taken taken, DayOfWeek day) {
    }

    private final ScheduleProblem problem;
    private final TimetableModel timetable;
    private final List<Stop> stops = new ArrayList<>();
    private final Map<Taken, Integer> placed = new HashMap<>();
    private final Set<TakenOn> days = new HashSet<>();
    private final Map<TimetableModel.Option, Set<Long>> lessons = new LinkedHashMap<>();

    private SimpleTimetable(ScheduleProblem problem, TimetableModel timetable) {
        this.problem = problem;
        this.timetable = timetable;
        problem.school().ifPresent(school -> school.hours().forEach(hour -> stops.add(
                new Stop(hour.startSlot(), hour.endSlot(), school.regionId()))));
    }

    /**
     * Makes the timetable.
     *
     * @param locked the locked lessons the model keeps, each one of its options
     * @return the lessons that take place, each with the ids of its students
     */
    static Map<TimetableModel.Option, Set<Long>> of(ScheduleProblem problem,
            TimetableModel timetable, List<PlacedLesson> locked) {
        SimpleTimetable made = new SimpleTimetable(problem, timetable);
        locked.forEach(made::placeLocked);
        timetable.options().stream()
                .sorted(LARGEST_THEN_EARLIEST)
                .forEach(made::placeIfItFits);
        return made.lessons;
    }

    private void placeLocked(PlacedLesson lesson) {
        Set<Long> students = lesson.seats().stream()
                .map(Seat::learnerId)
                .collect(Collectors.toUnmodifiableSet());
        timetable.options().stream()
                .filter(option -> SameLesson.is(option, lesson))
                .findFirst()
                .ifPresent(option -> place(option, students));
    }

    private void placeIfItFits(TimetableModel.Option option) {
        Candidate lesson = option.candidate();
        if (stops.stream().allMatch(stop -> leavesTimeFor(stop, lesson))) {
            // Those of the host region first: one of them must be in the lesson.
            List<Long> students = lesson.fittingLearnerIds().stream()
                    .filter(id -> needs(id, lesson))
                    .sorted(Comparator.comparing(id -> !livesThere(id, lesson)))
                    .limit(lesson.groupSize())
                    .toList();
            if (students.size() == lesson.groupSize()
                    && livesThere(students.getFirst(), lesson)) {
                place(option, Set.copyOf(students));
            }
        }
    }

    private void place(TimetableModel.Option option, Set<Long> students) {
        Candidate lesson = option.candidate();
        lessons.put(option, students);
        stops.add(new Stop(lesson.startSlot(), lesson.endSlot(), lesson.regionId()));
        for (long id : students) {
            Taken taken = new Taken(id, lesson.subjectId());
            placed.merge(taken, 1, Integer::sum);
            days.add(new TakenOn(taken, lesson.day()));
        }
    }

    /** Whether the student still wants a lesson of the subject, and may have it then. */
    private boolean needs(long learnerId, Candidate lesson) {
        Taken taken = new Taken(learnerId, lesson.subjectId());
        int wanted = timetable.learner(learnerId).course(lesson.subjectId())
                .map(Course::lessonsPerWeek)
                .orElse(0);
        return placed.getOrDefault(taken, 0) < wanted
                && !days.contains(new TakenOn(taken, lesson.day()))
                && problem.adjustments().forbidden().stream()
                        .filter(rule -> rule.learnerId() == learnerId)
                        .noneMatch(rule -> rule.forbids(lesson.subjectId(), lesson.startSlot(),
                                lesson.endSlot()));
    }

    private boolean livesThere(long learnerId, Candidate lesson) {
        return timetable.learner(learnerId).regionId() == lesson.regionId();
    }

    /** Whether the lesson ends before the stop, or starts after it, with time for the trip. */
    private boolean leavesTimeFor(Stop stop, Candidate lesson) {
        int gapSlots = Math.max(lesson.startSlot() - stop.endSlot(),
                stop.startSlot() - lesson.endSlot());
        return gapSlots * WeekWindow.SLOT_MINUTES
                >= problem.travel().minutes(stop.regionId(), lesson.regionId());
    }
}
