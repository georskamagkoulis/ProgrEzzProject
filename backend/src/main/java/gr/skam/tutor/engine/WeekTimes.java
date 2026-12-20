package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The other times a lesson may take in a rearranged week, worked out in plain Java before the
 * solver, as {@link CandidateGenerator} does for a build.
 *
 * <p>Every other time starts on the hour or half hour, at or after the change's first free
 * slot, lies inside the offered hours and inside a preference of each of the lesson's
 * students, is forbidden to none of them and stays clear of the school's hours. Beyond that:
 * <ul>
 *   <li>a lesson made up may also take the spare hours, where each student needs a preference
 *       or a spare window of their own ({@link MakeupHours}), but only on another day than its
 *       own or one it already missed: a student who cannot come one day is not asked again
 *       that day;</li>
 *   <li>another lesson moves only on its own day, and only if a lesson of that day is
 *       cancelled: a cancellation changes nothing on the days it does not touch;</li>
 *   <li>and only to a time no student likes less: by today's preferences, each one's rank
 *       there is no worse than the rank of the lesson's own time.</li>
 * </ul>
 * A lesson that starts before the first free slot has no other time.
 */
final class WeekTimes {

    private final WeekChange change;
    private final Map<Long, Learner> learnersById;
    private final Set<DayOfWeek> cancelledDays = EnumSet.noneOf(DayOfWeek.class);
    private final BitSet offered;
    private final BitSet withSpare;

    WeekTimes(WeekChange change) {
        this.change = change;
        this.learnersById = change.week().learners().stream()
                .collect(Collectors.toMap(Learner::id, Function.identity()));
        change.cancellations().forEach(cancellation -> cancelledDays.add(
                cancellation.lesson().time().day()));
        this.offered = slotsOf(change.week().offeredHours());
        this.withSpare = (BitSet) offered.clone();
        withSpare.or(slotsOf(change.makeupHours().offered()));
        // Spare hours over the school would be a data error; they are left out as well.
        change.week().school().ifPresent(school -> school.hours().forEach(hour -> {
            offered.clear(hour.startSlot(), hour.endSlot());
            withSpare.clear(hour.startSlot(), hour.endSlot());
        }));
    }

    /**
     * The lesson at each other time it may take, never at its own.
     *
     * @param makeUp whether the lesson is made up
     * @return the lesson at each time, in week order, each seat with its preference rank
     *         there; empty for a lesson that may not move
     */
    List<PlacedLesson> otherTimes(PlacedLesson lesson, boolean makeUp) {
        List<PlacedLesson> times = new ArrayList<>();
        if (!mayMove(lesson, makeUp)) {
            return times;
        }
        WeekWindow own = lesson.time();
        Set<DayOfWeek> missed = missedDays(lesson);
        BitSet allowed = makeUp ? withSpare : offered;
        int length = own.endSlot() - own.startSlot();
        int step = WeekWindow.SLOTS_PER_START;
        int first = Math.ceilDiv(change.firstFreeSlot(), step) * step;
        for (int start = allowed.nextSetBit(first); start >= 0;
                start = allowed.nextSetBit(start + 1)) {
            // A make-up goes to another day; any other lesson stays on its own day.
            DayOfWeek day = WeekWindow.dayOf(start);
            boolean sameDay = day == own.day();
            if (start % step == 0 && start != own.startSlot() && sameDay != makeUp
                    && !missed.contains(day)
                    && allowed.nextClearBit(start) >= start + length) {
                at(lesson, start, start + length, makeUp).ifPresent(times::add);
            }
        }
        return times;
    }

    /** The days a cancelled lesson must avoid besides its own; none for any other lesson. */
    private Set<DayOfWeek> missedDays(PlacedLesson lesson) {
        return change.cancellations().stream()
                .filter(cancellation -> cancellation.lesson().equals(lesson))
                .findFirst()
                .map(Cancellation::missedDays)
                .orElse(Set.of());
    }

    /** Not begun, and a make-up or on a day with a cancellation. */
    private boolean mayMove(PlacedLesson lesson, boolean makeUp) {
        return lesson.time().startSlot() >= change.firstFreeSlot()
                && (makeUp || cancelledDays.contains(lesson.time().day()));
    }

    /**
     * The lesson at another time, if every student may take it and, unless it is made up
     * (a make-up may take any preferred time, and the students' spare windows), none of them
     * likes it less than its own time. Both ranks come from today's preferences, not from the
     * ranks stored with the timetable, which a student may have reordered since; a student
     * whose own time is no longer in any preference likes every preferred time at least as
     * much.
     */
    private Optional<PlacedLesson> at(PlacedLesson lesson, int startSlot, int endSlot,
            boolean makeUp) {
        List<Seat> seats = new ArrayList<>();
        WeekWindow own = lesson.time();
        for (Seat seat : lesson.seats()) {
            Optional<Learner> learner = Optional.ofNullable(learnersById.get(seat.learnerId()));
            OptionalInt rank = learner.map(it -> it.rankOf(startSlot, endSlot))
                    .orElse(OptionalInt.empty());
            if (rank.isEmpty() && makeUp
                    && change.makeupHours().suits(seat.learnerId(), startSlot, endSlot)) {
                rank = OptionalInt.of(Seat.NOT_A_PREFERENCE);
            }
            int ownRank = learner.map(it -> it.rankOf(own.startSlot(), own.endSlot()))
                    .orElse(OptionalInt.empty())
                    .orElse(Integer.MAX_VALUE);
            if (rank.isEmpty() || (!makeUp && rank.getAsInt() > ownRank)) {
                return Optional.empty();
            }
            seats.add(new Seat(seat.learnerId(), rank.getAsInt()));
        }
        WeekWindow time = new WeekWindow(WeekWindow.dayOf(startSlot),
                WeekWindow.timeOf(startSlot), WeekWindow.timeOf(endSlot));
        PlacedLesson there = new PlacedLesson(lesson.subjectId(), time, lesson.hostLearnerId(),
                lesson.regionId(), seats);
        boolean forbidden = change.week().adjustments().forbidden().stream()
                .anyMatch(rule -> rule.forbids(there));
        return forbidden ? Optional.empty() : Optional.of(there);
    }

    private static BitSet slotsOf(List<WeekWindow> windows) {
        BitSet slots = new BitSet();
        windows.forEach(window -> slots.set(window.startSlot(), window.endSlot()));
        return slots;
    }
}
