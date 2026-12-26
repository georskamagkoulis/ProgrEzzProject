package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * How large the solver's model of some candidate lessons would be, worked out before any of it
 * is built: memory follows the number of yes/no variables, and most of them are trips.
 *
 * <p>The trips between lessons grow with the square of a day's candidates, so they are counted
 * by region and time, not one by one.
 */
final class ModelSize {

    /** From home to the lesson, and from the lesson home. */
    private static final int HOME_TRIPS = 2;

    /** A place and a slot: where and when lessons start, or end. */
    private record Moment(long regionId, int slot) {
    }

    private ModelSize() {
        // Static helper only.
    }

    /**
     * Counts the variables: one per candidate, one per student who may join it, and one per trip
     * {@link TravelRoutes} would add. The trips to and from the tutoring school, whose hours the
     * teacher sets and no form can add to, are left out.
     *
     * @param candidates the lessons that could take place
     * @param travel the trips between their regions
     * @return the number of variables; 0 for no candidates
     */
    static long of(List<Candidate> candidates, TravelMatrix travel) {
        Map<DayOfWeek, List<Candidate>> byDay = candidates.stream()
                .collect(Collectors.groupingBy(Candidate::day));
        return candidates.stream().mapToLong(ModelSize::ofLesson).sum()
                + byDay.values().stream().mapToLong(day -> trips(day, travel)).sum();
    }

    /** The variables a candidate needs whatever the others are: itself and its seats. */
    static long ofLesson(Candidate candidate) {
        return 1L + candidate.fittingLearnerIds().size();
    }

    private static long trips(Collection<Candidate> sameDay, TravelMatrix travel) {
        Map<Moment, Long> starts = new HashMap<>();
        Map<Moment, Long> ends = new HashMap<>();
        for (Candidate lesson : sameDay) {
            starts.merge(new Moment(lesson.regionId(), lesson.startSlot()), 1L, Long::sum);
            ends.merge(new Moment(lesson.regionId(), lesson.endSlot()), 1L, Long::sum);
        }
        long trips = (long) HOME_TRIPS * sameDay.size();
        for (Map.Entry<Moment, Long> end : ends.entrySet()) {
            for (Map.Entry<Moment, Long> start : starts.entrySet()) {
                if (timeForTrip(end.getKey(), start.getKey(), travel)) {
                    trips += end.getValue() * start.getValue();
                }
            }
        }
        return trips;
    }

    private static boolean timeForTrip(Moment end, Moment start, TravelMatrix travel) {
        int gapMinutes = (start.slot() - end.slot()) * WeekWindow.SLOT_MINUTES;
        return gapMinutes >= travel.minutes(end.regionId(), start.regionId());
    }
}
