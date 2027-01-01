package gr.skam.tutor.dto;

import java.time.DayOfWeek;
import java.util.List;

import gr.skam.tutor.entity.WishedDays;

/**
 * The teacher's wishes that a timetable does not keep, with the lessons to look at.
 *
 * @param regions the wishes about regions, by region id
 * @param days the wishes about days, Monday first
 */
public record WishesNotKept(List<OfRegion> regions, List<OfDay> days) {

    /** Every wish is kept, or there are none. */
    public static final WishesNotKept NONE = new WishesNotKept(List.of(), List.of());

    /** Keeps unmodifiable copies of the lists. */
    public WishesNotKept {
        regions = List.copyOf(regions);
        days = List.copyOf(days);
    }

    /**
     * A region with lessons on days the teacher would rather not go there.
     *
     * @param region the region's name
     * @param rule whether {@code days} are the only ones wished, or the ones to avoid
     * @param days the days of the wish, Monday first
     * @param lessonIds the lessons there on the other days, or on the ones to avoid, in week
     *                  order; never empty
     */
    public record OfRegion(String region, WishedDays rule, List<DayOfWeek> days,
            List<Long> lessonIds) {

        /** Keeps unmodifiable copies of the lists. */
        public OfRegion {
            days = List.copyOf(days);
            lessonIds = List.copyOf(lessonIds);
        }
    }

    /**
     * A day with more lessons than the teacher wished.
     *
     * @param day the day
     * @param atMost the most lessons wished
     * @param lessonIds all the lessons of the day, in order of time; more than {@code atMost}
     */
    public record OfDay(DayOfWeek day, int atMost, List<Long> lessonIds) {

        /** Keeps an unmodifiable copy of the lessons. */
        public OfDay {
            lessonIds = List.copyOf(lessonIds);
        }
    }
}
