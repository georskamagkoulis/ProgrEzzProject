package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.ChangeReason;
import gr.skam.tutor.dto.DayWishInput;
import gr.skam.tutor.dto.RegionWishInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChange;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.WishesInput;
import gr.skam.tutor.dto.WishesNotKept;
import gr.skam.tutor.entity.WishedDays;
import gr.skam.tutor.exception.TimetablesChangedException;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The teacher's wishes from the database to the timetables, on the active timetable of
 * {@link ActiveTimetableFixtures}, built without any: Άννα and Νίκος on Tuesday, Ελένη on
 * Thursday, all in Γαλάτσι. Άννα and Νίκος can come on Thursday too, as a third choice.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class WishedBuildTest {

    private static final String GALATSI = "Γαλάτσι";
    private static final List<DayOfWeek> ALL_BUT_THURSDAY = List.of(DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
            DayOfWeek.SUNDAY);

    private final ActiveTimetableFixtures timetables;
    private final WishService wishes;
    private final ScheduleService schedules;
    private final TimetableService service;
    private final SavedBuilds saved;

    private Active active;

    WishedBuildTest(ActiveTimetableFixtures timetables, WishService wishes,
            ScheduleService schedules, TimetableService service, SavedBuilds saved) {
        this.timetables = timetables;
        this.wishes = wishes;
        this.schedules = schedules;
        this.service = service;
        this.saved = saved;
    }

    @BeforeEach
    void activate() {
        active = timetables.activate("wished-build@example.gr");
    }

    private void wish(WishedDays rule, List<DayOfWeek> days, DayWishInput... mosts) {
        wishes.replaceWishes(active.teacherId(), new WishesInput(
                List.of(new RegionWishInput(timetables.regionId(), rule, days)),
                List.of(mosts)));
    }

    private Timetable inUse() {
        return service.active(active.teacherId()).orElseThrow();
    }

    @Test
    void theTimetableInUseSaysThatTheWishesAreNewerAndWhichItDoesNotKeep() {
        assertThat(inUse().wishesNotKept()).isEqualTo(WishesNotKept.NONE);
        List<Long> onTuesday = List.of(active.lessonOfAnna().id(), active.lessonOfNikos().id());

        wish(WishedDays.ONLY_ON, List.of(DayOfWeek.THURSDAY),
                new DayWishInput(DayOfWeek.TUESDAY, 1),
                new DayWishInput(DayOfWeek.THURSDAY, 1));

        assertThat(inUse().changes()).containsExactly(
                new TimetableChange(ChangeReason.WISHES_CHANGED, List.of(), List.of()));
        assertThat(inUse().wishesNotKept()).isEqualTo(new WishesNotKept(
                List.of(new WishesNotKept.OfRegion(GALATSI, WishedDays.ONLY_ON,
                        List.of(DayOfWeek.THURSDAY), onTuesday)),
                List.of(new WishesNotKept.OfDay(DayOfWeek.TUESDAY, 1, onTuesday))));
    }

    @Test
    void theNextBuildKeepsTheWishesAndSaysWhatEachAlternativeBreaks() {
        wish(WishedDays.NOT_ON, ALL_BUT_THURSDAY);

        TimetableChoices choices = schedules.generate(active.teacherId());

        assertThat(choices.best().lessons()).extracting(TimetableLesson::day)
                .containsOnly(DayOfWeek.THURSDAY).hasSize(3);
        assertThat(choices.best().wishesNotKept()).isEqualTo(WishesNotKept.NONE);
        assertThat(choices.best().changes()).isEmpty();
        // Every lesson moves in an alternative, and only Ελένη has another choice on Thursday.
        assertThat(choices.alternatives()).isNotEmpty().allSatisfy(alternative -> {
            List<WishesNotKept.OfRegion> notKept = alternative.timetable().wishesNotKept()
                    .regions();
            assertThat(notKept).singleElement().satisfies(region ->
                    assertThat(region.lessonIds()).hasSize(alternative.pays().brokenWishes()));
        });
    }

    @Test
    void aWishAboutADayReachesTheEngine() {
        wishes.replaceWishes(active.teacherId(), new WishesInput(List.of(),
                List.of(new DayWishInput(DayOfWeek.TUESDAY, 0))));

        assertThat(schedules.generate(active.teacherId()).best().lessons())
                .extracting(TimetableLesson::day).containsOnly(DayOfWeek.THURSDAY);
    }

    /**
     * Only Thursday, and at most two then: even the best breaks one wish. Read from the
     * database, as the app does, each alternative must pay the difference from it.
     */
    @Test
    void whatEachTimetableBreaksIsSavedWithIt() {
        wish(WishedDays.ONLY_ON, List.of(DayOfWeek.THURSDAY),
                new DayWishInput(DayOfWeek.THURSDAY, 2));
        TimetableChoices built = schedules.generate(active.teacherId());

        TimetableChoices read = saved.latest(active.teacherId(), Optional.empty(), List.of())
                .orElseThrow();

        assertThat(read).isEqualTo(built);
        assertThat(broken(read.best())).isEqualTo(1);
        assertThat(read.alternatives())
                .allSatisfy(alternative -> assertThat(alternative.pays().brokenWishes())
                        .isEqualTo(broken(alternative.timetable()) - 1))
                .anySatisfy(alternative -> assertThat(alternative.pays().brokenWishes())
                        .isPositive());
    }

    /** As the engine counts: once for each lesson of a region, once for each above the most. */
    private static int broken(Timetable timetable) {
        WishesNotKept notKept = timetable.wishesNotKept();
        return notKept.regions().stream().mapToInt(wish -> wish.lessonIds().size()).sum()
                + notKept.days().stream()
                        .mapToInt(wish -> wish.lessonIds().size() - wish.atMost()).sum();
    }

    @Test
    void oneMoreAlternativeFollowsTheWishesToo() {
        wish(WishedDays.ONLY_ON, List.of(DayOfWeek.THURSDAY));
        TimetableChoices choices = schedules.generate(active.teacherId());
        assertThat(choices.best().wishesNotKept()).isEqualTo(WishesNotKept.NONE);

        assertThat(schedules.another(active.teacherId())).hasValueSatisfying(alternative ->
                assertThat(alternative.timetable().wishesNotKept().regions()).singleElement()
                        .satisfies(region -> assertThat(region.lessonIds())
                                .hasSize(alternative.pays().brokenWishes()).isNotEmpty()));
    }

    @Test
    void oneMoreAlternativeIsRefusedAfterTheWishesChange() {
        wish(WishedDays.ONLY_ON, List.of(DayOfWeek.THURSDAY));

        assertThatThrownBy(() -> schedules.another(active.teacherId()))
                .isInstanceOf(TimetablesChangedException.class);
    }
}
