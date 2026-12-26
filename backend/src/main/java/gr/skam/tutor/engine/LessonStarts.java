package gr.skam.tutor.engine;

import java.util.Set;

/**
 * At which times of day the lessons of a build may start: on :00 and :30, or, for a week with
 * too many options, on :00 only, which leaves about a quarter of the possible trips.
 *
 * @param halfHours whether every start on :30 is allowed
 * @param kept without them, the slots on :30 where lessons may start all the same
 */
record LessonStarts(boolean halfHours, Set<Integer> kept) {

    /** On :00 and :30, as every build tries first. */
    static final LessonStarts ALL = new LessonStarts(true, Set.of());

    LessonStarts {
        kept = Set.copyOf(kept);
    }

    /** On :00, and at these slots. */
    static LessonStarts onTheHourAnd(Set<Integer> kept) {
        return new LessonStarts(false, kept);
    }

    /** Whether lessons may start at this slot, itself on :00 or :30. */
    boolean allow(int slot) {
        return halfHours || onTheHour(slot) || kept.contains(slot);
    }

    static boolean onTheHour(int slot) {
        return slot % WeekWindow.SLOTS_PER_HOUR == 0;
    }
}
