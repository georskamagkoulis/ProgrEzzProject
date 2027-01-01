package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import gr.skam.tutor.dto.DayWishInput;
import gr.skam.tutor.dto.RegionWishInput;
import gr.skam.tutor.dto.WishesInput;
import gr.skam.tutor.entity.WishedDays;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ServiceTestConfig.problemsOf;
import static org.assertj.core.api.Assertions.assertThat;

/** Saving what a teacher wishes; what it does to the timetables is in {@link WishedBuildTest}. */
@DataJpaTest
@Import(ServiceTestConfig.class)
class WishServiceTest {

    private static final WishesInput NOTHING = new WishesInput(List.of(), List.of());
    private static final DayWishInput TWO_ON_FRIDAY = new DayWishInput(DayOfWeek.FRIDAY, 2);

    private final WishService service;
    private final RegionService regions;
    private final StudentFixtures fixtures;
    private final TeacherRepository teachers;

    private Long teacherId;
    private Long galatsi;
    private Long kypseli;

    WishServiceTest(WishService service, RegionService regions, StudentFixtures fixtures,
            TeacherRepository teachers) {
        this.service = service;
        this.regions = regions;
        this.fixtures = fixtures;
        this.teachers = teachers;
    }

    @BeforeEach
    void createTeacher() {
        teacherId = fixtures.teacher("maria@example.gr");
        galatsi = fixtures.regionId("Γαλάτσι");
        kypseli = fixtures.regionId("Κυψέλη");
    }

    private static RegionWishInput only(Long regionId, DayOfWeek... days) {
        return new RegionWishInput(regionId, WishedDays.ONLY_ON, List.of(days));
    }

    private int changes() {
        return teachers.findById(teacherId).orElseThrow().getAdjustmentsVersion();
    }

    @Test
    void newWishesReplaceTheOldOnesAndComeBackInOrder() {
        assertThat(service.wishes(teacherId)).isEqualTo(NOTHING);
        service.replaceWishes(teacherId, new WishesInput(
                List.of(only(galatsi, DayOfWeek.MONDAY)), List.of(TWO_ON_FRIDAY)));

        RegionWishInput later = new RegionWishInput(Math.max(galatsi, kypseli),
                WishedDays.NOT_ON, List.of(DayOfWeek.FRIDAY));
        Long earlier = Math.min(galatsi, kypseli);
        DayWishInput mondayOff = new DayWishInput(DayOfWeek.MONDAY, 0);
        service.replaceWishes(teacherId, new WishesInput(
                List.of(later, only(earlier, DayOfWeek.THURSDAY, DayOfWeek.TUESDAY,
                        DayOfWeek.THURSDAY)),
                List.of(TWO_ON_FRIDAY, mondayOff)));

        assertThat(service.wishes(teacherId)).isEqualTo(new WishesInput(
                List.of(only(earlier, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY), later),
                List.of(mondayOff, TWO_ON_FRIDAY)));
        Long another = fixtures.teacher("nikos@example.gr");
        assertThat(service.wishes(another)).isEqualTo(NOTHING);
    }

    @Test
    void onlyARealChangeCounts() {
        service.replaceWishes(teacherId, NOTHING);
        assertThat(changes()).isZero();

        service.replaceWishes(teacherId, new WishesInput(
                List.of(only(galatsi, DayOfWeek.MONDAY, DayOfWeek.TUESDAY)), List.of()));
        service.replaceWishes(teacherId, new WishesInput(
                List.of(only(galatsi, DayOfWeek.TUESDAY, DayOfWeek.MONDAY)), List.of()));
        assertThat(changes()).isEqualTo(1);

        service.replaceWishes(teacherId, new WishesInput(null, null));
        assertThat(service.wishes(teacherId)).isEqualTo(NOTHING);
        assertThat(changes()).isEqualTo(2);
    }

    @Test
    void aRegionThatIsRemovedTakesItsWishAlongAndTheOthersStay() {
        service.replaceWishes(teacherId, new WishesInput(
                List.of(only(galatsi, DayOfWeek.MONDAY), only(kypseli, DayOfWeek.FRIDAY)),
                List.of(TWO_ON_FRIDAY)));

        regions.remove(teacherId, kypseli);

        assertThat(service.wishes(teacherId)).isEqualTo(new WishesInput(
                List.of(only(galatsi, DayOfWeek.MONDAY)), List.of(TWO_ON_FRIDAY)));
        assertThat(changes()).isEqualTo(2);
        // One without a wish changes nothing for the timetables.
        regions.remove(teacherId, fixtures.regionId("Πεύκη"));
        assertThat(changes()).isEqualTo(2);
    }

    @Test
    void everyProblemIsReportedAndNothingIsSaved() {
        List<RegionWishInput> wished = new ArrayList<>(List.of(
                only(galatsi, DayOfWeek.MONDAY),
                only(galatsi, DayOfWeek.TUESDAY),
                only(-1L, DayOfWeek.MONDAY),
                only(kypseli, DayOfWeek.values()),
                new RegionWishInput(null, null, null)));
        wished.add(null);
        List<DayWishInput> days = List.of(TWO_ON_FRIDAY, new DayWishInput(DayOfWeek.FRIDAY, 3),
                new DayWishInput(DayOfWeek.MONDAY, 21), new DayWishInput(null, null));

        assertThat(problemsOf(() -> service.replaceWishes(teacherId,
                new WishesInput(wished, days)))).containsExactlyInAnyOrder(
                        new DataProblem("regions[1].regionId", ProblemCode.DUPLICATE),
                        new DataProblem("regions[2].regionId", ProblemCode.UNKNOWN_REGION),
                        new DataProblem("regions[3].days", ProblemCode.INVALID),
                        new DataProblem("regions[4].regionId", ProblemCode.REQUIRED),
                        new DataProblem("regions[4].rule", ProblemCode.REQUIRED),
                        new DataProblem("regions[4].days", ProblemCode.REQUIRED),
                        new DataProblem("regions[5]", ProblemCode.REQUIRED),
                        new DataProblem("days[1].day", ProblemCode.DUPLICATE),
                        new DataProblem("days[2].atMost", ProblemCode.OUT_OF_RANGE),
                        new DataProblem("days[3].day", ProblemCode.REQUIRED),
                        new DataProblem("days[3].atMost", ProblemCode.REQUIRED));
        assertThat(service.wishes(teacherId)).isEqualTo(NOTHING);
    }

    @Test
    void tenWishesAreEnough() {
        List<RegionWishInput> five = Stream.of("Γαλάτσι", "Κυψέλη", "Πατήσια", "Ψυχικό", "Πεύκη")
                .map(name -> only(fixtures.regionId(name), DayOfWeek.MONDAY))
                .toList();
        List<DayWishInput> days = Stream.of(DayOfWeek.values())
                .map(day -> new DayWishInput(day, 3))
                .toList();

        service.replaceWishes(teacherId, new WishesInput(five, days.subList(0, 5)));

        assertThat(problemsOf(() -> service.replaceWishes(teacherId,
                new WishesInput(five, days.subList(0, 6))))).containsExactly(
                        new DataProblem("wishes", ProblemCode.TOO_LONG));
    }
}
