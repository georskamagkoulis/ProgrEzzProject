package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.Objects;
import java.util.Set;

/**
 * Something the teacher would like of every timetable. A wish, not a rule: the engine breaks
 * it rather than raise the cost of the lessons left out, or leave a student who asked for a
 * group alone, but gives a student a later choice rather than break it. When not every lesson
 * fits, it may decide which of equally costly ones stays out. {@link Score#brokenWishes} counts
 * how often wishes are broken.
 */
public sealed interface TeacherWish {

    /**
     * Lessons in a region on some days only, such as "in Kypseli only on Tuesdays", or "not in
     * Galatsi on Fridays" with every other day. Each lesson there on another day breaks it once.
     *
     * @param regionId the region of the home where the lesson takes place
     * @param days the days the teacher would go there; not empty
     */
    record RegionDays(long regionId, Set<DayOfWeek> days) implements TeacherWish {

        /**
         * Keeps an unmodifiable copy of the days.
         *
         * @param regionId see the record
         * @param days see the record
         * @throws NullPointerException if {@code days} is or holds {@code null}
         * @throws IllegalArgumentException if {@code days} is empty
         */
        public RegionDays {
            days = Set.copyOf(days);
            if (days.isEmpty()) {
                throw new IllegalArgumentException("a region needs at least one day");
            }
        }

        boolean isBrokenBy(Candidate lesson) {
            return lesson.regionId() == regionId && !days.contains(lesson.day());
        }
    }

    /**
     * No more than some lessons on a day. Each lesson above that breaks it once; a group is one
     * lesson.
     *
     * @param day the day
     * @param lessons the most lessons the teacher would like then; 0 for a day off
     */
    record AtMostOn(DayOfWeek day, int lessons) implements TeacherWish {

        /**
         * Checks the wish as it is created.
         *
         * @param day see the record
         * @param lessons see the record
         * @throws NullPointerException if {@code day} is {@code null}
         * @throws IllegalArgumentException if {@code lessons} is negative
         */
        public AtMostOn {
            Objects.requireNonNull(day, "day");
            if (lessons < 0) {
                throw new IllegalArgumentException("negative number of lessons: " + lessons);
            }
        }
    }
}
