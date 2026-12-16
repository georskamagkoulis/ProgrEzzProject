package gr.skam.tutor.engine;

import java.util.List;

/**
 * The tutoring school where the teacher also works: fixed hours, in one region, that are part
 * of the teacher's route on the days they fall.
 *
 * <p>The route must pass through every window of the school's hours, one after the other, so
 * the windows must not overlap: two overlapping windows could never both be on a day's route,
 * and no timetable at all would exist.
 *
 * @param regionId the school's region; only the region, as for students
 * @param hours the school's hours in the week; at least one, no two overlapping
 */
public record School(long regionId, List<WeekWindow> hours) {

    /**
     * Keeps an unmodifiable copy of the hours.
     *
     * @throws NullPointerException if {@code hours} or one of them is {@code null}
     * @throws IllegalArgumentException if there are no hours or two of them overlap
     */
    public School {
        hours = List.copyOf(hours);
        if (hours.isEmpty()) {
            throw new IllegalArgumentException("a school has at least one window of hours");
        }
        for (int i = 0; i < hours.size(); i++) {
            for (int j = i + 1; j < hours.size(); j++) {
                if (overlap(hours.get(i), hours.get(j))) {
                    throw new IllegalArgumentException("overlapping school hours: "
                            + hours.get(i) + " and " + hours.get(j));
                }
            }
        }
    }

    /**
     * Tells whether two windows share time. Windows that only touch, such as 17:00-19:00 and
     * 19:00-20:00, do not.
     */
    static boolean overlap(WeekWindow one, WeekWindow other) {
        return one.day() == other.day() && one.startSlot() < other.endSlot()
                && other.startSlot() < one.endSlot();
    }
}
