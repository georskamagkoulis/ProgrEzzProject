package gr.skam.tutor.repository;

import java.time.DayOfWeek;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import gr.skam.tutor.entity.LessonDuration;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.TeacherTimeWindow;
import gr.skam.tutor.entity.TravelTime;
import gr.skam.tutor.entity.WindowKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import static org.assertj.core.api.Assertions.assertThat;

/** Saves and reads what a teacher enters about their own week: windows, durations, travel. */
@DataJpaTest
class TeacherSetupRepositoryTest {

    private final TeacherTimeWindowRepository windows;
    private final LessonDurationRepository durations;
    private final TravelTimeRepository travelTimes;
    private final RegionRepository regions;
    private final TestEntityManager entityManager;

    private Teacher teacher;

    TeacherSetupRepositoryTest(TeacherTimeWindowRepository windows,
            LessonDurationRepository durations, TravelTimeRepository travelTimes,
            RegionRepository regions, TestEntityManager entityManager) {
        this.windows = windows;
        this.durations = durations;
        this.travelTimes = travelTimes;
        this.regions = regions;
        this.entityManager = entityManager;
    }

    @BeforeEach
    void setUp() {
        teacher = entityManager.persist(Fixtures.teacher("maria@example.com"));
    }

    private void addWindow(WindowKind kind, DayOfWeek day, String start, String end) {
        windows.save(new TeacherTimeWindow(teacher, kind, Fixtures.interval(day, start, end)));
    }

    @Test
    void windowsComeBackInWeekOrder() {
        addWindow(WindowKind.WORK, DayOfWeek.FRIDAY, "10:00", "14:00");
        addWindow(WindowKind.BLOCKED, DayOfWeek.MONDAY, "18:00", "21:00");
        addWindow(WindowKind.WORK, DayOfWeek.MONDAY, "09:00", "13:00");
        entityManager.flush();
        entityManager.clear();

        List<TeacherTimeWindow> week = windows.findInWeekOrder(teacher.getId());

        assertThat(week).extracting(TeacherTimeWindow::getInterval).containsExactly(
                Fixtures.interval(DayOfWeek.MONDAY, "09:00", "13:00"),
                Fixtures.interval(DayOfWeek.MONDAY, "18:00", "21:00"),
                Fixtures.interval(DayOfWeek.FRIDAY, "10:00", "14:00"));
        assertThat(week).extracting(TeacherTimeWindow::getKind)
                .containsExactly(WindowKind.WORK, WindowKind.BLOCKED, WindowKind.WORK);
    }

    @Test
    void anotherTeachersWindowsAreNotListed() {
        addWindow(WindowKind.WORK, DayOfWeek.MONDAY, "09:00", "13:00");
        Teacher other = entityManager.persist(Fixtures.teacher("other@example.com"));

        assertThat(windows.findInWeekOrder(other.getId())).isEmpty();
    }

    @Test
    void durationsComeBackFromOneStudentUp() {
        durations.save(new LessonDuration(teacher, 3, 120));
        durations.save(new LessonDuration(teacher, 1, 60));
        durations.save(new LessonDuration(teacher, 2, 90));
        entityManager.flush();
        entityManager.clear();

        List<LessonDuration> rules = durations.findByTeacherIdOrderByGroupSizeAsc(teacher.getId());

        assertThat(rules).extracting(LessonDuration::getGroupSize).containsExactly(1, 2, 3);
        assertThat(rules).extracting(LessonDuration::getMinutes).containsExactly(60, 90, 120);
    }

    @Test
    void travelPairIsStoredOnceWhicheverWayItIsEntered() {
        List<Region> byId = Stream.of("Γαλάτσι", "Νέο Ηράκλειο")
                .map(name -> regions.findByName(name).orElseThrow())
                .sorted(Comparator.comparing(Region::getId))
                .toList();
        Region earlier = byId.getFirst();
        Region later = byId.getLast();

        travelTimes.save(new TravelTime(teacher, later, earlier, 15));
        entityManager.flush();
        entityManager.clear();

        assertThat(travelTimes.findByTeacherId(teacher.getId())).singleElement()
                .satisfies(travel -> {
                    assertThat(travel.getFromRegion().getId()).isEqualTo(earlier.getId());
                    assertThat(travel.getToRegion().getId()).isEqualTo(later.getId());
                    assertThat(travel.getMinutes()).isEqualTo(15);
                });
    }

    // Only completeness is checked: where accented names such as "Άγιος" sort depends on the
    // database collation, which differs between H2 and PostgreSQL.
    @Test
    void regionListIsSeeded() {
        List<Region> all = regions.findAllByOrderByNameAsc();

        assertThat(all).hasSize(25).extracting(Region::getName)
                .contains("Γαλάτσι", "Άγιος Δημήτριος", "Νέο Ηράκλειο");
    }
}
