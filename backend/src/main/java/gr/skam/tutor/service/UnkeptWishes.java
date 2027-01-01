package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import gr.skam.tutor.dto.WishesInput;
import gr.skam.tutor.dto.WishesNotKept;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.SavedLesson;
import gr.skam.tutor.entity.WeeklyInterval;

/**
 * Finds which of the teacher's wishes a saved timetable does not keep, by the lessons it has
 * now and today's wishes. While neither changed since the build, it counts what the engine
 * counted ({@code Score.brokenWishes}).
 */
final class UnkeptWishes {

    private UnkeptWishes() {
        // Static helper only.
    }

    /**
     * Compares lessons with wishes.
     *
     * @param lessons the timetable's lessons, in week order
     * @param wishes the teacher's wishes today
     * @param names today's names of the regions
     * @return the wishes not kept, in the order of {@code wishes}
     */
    static WishesNotKept of(List<SavedLesson> lessons, WishesInput wishes, NameBook names) {
        List<WishesNotKept.OfRegion> regions = wishes.regions().stream()
                .map(wish -> {
                    Set<DayOfWeek> welcome = SavedWishes.welcomeDays(wish);
                    return new WishesNotKept.OfRegion(names.region(wish.regionId()),
                            wish.rule(), wish.days(),
                            idsOf(lessons, lesson -> isIn(lesson, wish.regionId())
                                    && !welcome.contains(dayOf(lesson))));
                })
                .filter(wish -> !wish.lessonIds().isEmpty())
                .toList();
        List<WishesNotKept.OfDay> days = wishes.days().stream()
                .map(wish -> new WishesNotKept.OfDay(wish.day(), wish.atMost(),
                        idsOf(lessons, lesson -> dayOf(lesson) == wish.day())))
                .filter(wish -> wish.lessonIds().size() > wish.atMost())
                .toList();
        return new WishesNotKept(regions, days);
    }

    private static List<Long> idsOf(List<SavedLesson> lessons, Predicate<SavedLesson> which) {
        return lessons.stream().filter(which).map(SavedLesson::getId).toList();
    }

    private static boolean isIn(SavedLesson lesson, Long regionId) {
        LessonHome home = lesson.getHome();
        return home.regionId().equals(regionId);
    }

    private static DayOfWeek dayOf(SavedLesson lesson) {
        WeeklyInterval time = lesson.getInterval();
        return time.day();
    }
}
