package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import gr.skam.tutor.dto.DayWishInput;
import gr.skam.tutor.dto.RegionWishInput;
import gr.skam.tutor.dto.WishesInput;
import gr.skam.tutor.engine.TeacherWish;
import gr.skam.tutor.entity.DayWish;
import gr.skam.tutor.entity.RegionWish;
import gr.skam.tutor.entity.WishedDays;
import gr.skam.tutor.repository.DayWishRepository;
import gr.skam.tutor.repository.RegionWishRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Component;

/**
 * Reads and writes what the teachers wish of their timetables, and counts each change. Runs
 * inside the caller's transaction; to write, the caller holds the teacher's lock.
 */
@Component
class SavedWishes {

    private final TeacherRepository teachers;
    private final RegionWishRepository regionWishes;
    private final DayWishRepository dayWishes;

    SavedWishes(TeacherRepository teachers, RegionWishRepository regionWishes,
            DayWishRepository dayWishes) {
        this.teachers = teachers;
        this.regionWishes = regionWishes;
        this.dayWishes = dayWishes;
    }

    /** The wishes by region id and by day; empty lists for a teacher with none. */
    WishesInput of(Long teacherId) {
        return new WishesInput(
                regionWishes.findByTeacherIdOrderByRegionId(teacherId).stream()
                        .map(wish -> new RegionWishInput(wish.getRegionId(), wish.getRule(),
                                wish.getDays()))
                        .toList(),
                dayWishes.findByTeacherIdOrderByDay(teacherId).stream()
                        .map(wish -> new DayWishInput(wish.getDay(), wish.getAtMost()))
                        .toList());
    }

    /** The same wishes in the engine's form. */
    List<TeacherWish> forEngine(Long teacherId) {
        WishesInput wishes = of(teacherId);
        Stream<TeacherWish> regions = wishes.regions().stream()
                .map(wish -> new TeacherWish.RegionDays(wish.regionId(), welcomeDays(wish)));
        Stream<TeacherWish> days = wishes.days().stream()
                .map(wish -> new TeacherWish.AtMostOn(wish.day(), wish.atMost()));
        return Stream.concat(regions, days).toList();
    }

    /** The days the teacher would go to the region. */
    static Set<DayOfWeek> welcomeDays(RegionWishInput wish) {
        return wish.rule() == WishedDays.ONLY_ON ? EnumSet.copyOf(wish.days())
                : EnumSet.complementOf(EnumSet.copyOf(wish.days()));
    }

    /**
     * Saves the wishes in place of the old ones. Clears the persistence context.
     *
     * @param wishes checked wishes, without missing parts
     */
    void replace(Long teacherId, WishesInput wishes) {
        regionWishes.deleteByTeacherId(teacherId);
        dayWishes.deleteByTeacherId(teacherId);
        regionWishes.saveAll(wishes.regions().stream()
                .map(wish -> new RegionWish(teacherId, wish.regionId(), wish.rule(),
                        wish.days()))
                .toList());
        dayWishes.saveAll(wishes.days().stream()
                .map(wish -> new DayWish(teacherId, wish.day(), wish.atMost()))
                .toList());
        countChange(teacherId);
    }

    /** Deletes the wish about a region, if there is one. Clears the persistence context. */
    void forgetRegion(Long teacherId, Long regionId) {
        if (regionWishes.deleteByTeacherIdAndRegionId(teacherId, regionId) > 0) {
            countChange(teacherId);
        }
    }

    private void countChange(Long teacherId) {
        Teachers.require(teachers, teacherId).wishesChanged();
    }
}
