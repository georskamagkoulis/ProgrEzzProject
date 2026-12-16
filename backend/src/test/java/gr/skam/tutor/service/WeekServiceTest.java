package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.RegionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ServiceTestConfig.problemsOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(ServiceTestConfig.class)
class WeekServiceTest {

    private final WeekService service;
    private final TeacherService teachers;
    private final RegionRepository regions;

    private Long teacherId;

    WeekServiceTest(WeekService service, TeacherService teachers, RegionRepository regions) {
        this.service = service;
        this.teachers = teachers;
        this.regions = regions;
    }

    @BeforeEach
    void createTeacher() {
        teacherId = teachers.register(new TeacherInput("Μαρία", "maria@example.gr"));
    }

    private Long regionId(String name) {
        return regions.findByName(name).orElseThrow().getId();
    }

    private static WindowInput window(DayOfWeek day, String start, String end) {
        return new WindowInput(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static WeeklyInterval interval(DayOfWeek day, String start, String end) {
        return new WeeklyInterval(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    @Test
    void offeredHoursAreWorkMinusBlockedWithoutMakeup() {
        service.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00")),
                List.of(window(DayOfWeek.TUESDAY, "18:00", "19:00")),
                List.of(window(DayOfWeek.SATURDAY, "10:00", "12:00")), regionId("Κυψέλη")));

        assertThat(service.offeredHours(teacherId)).containsExactly(
                interval(DayOfWeek.TUESDAY, "16:00", "18:00"),
                interval(DayOfWeek.TUESDAY, "19:00", "21:00"));
    }

    @Test
    void aNewWeekReplacesTheOldOne() {
        service.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.MONDAY, "16:00", "20:00")), List.of(), List.of()));
        service.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.FRIDAY, "17:00", "19:00")), List.of(), List.of()));

        assertThat(service.offeredHours(teacherId))
                .containsExactly(interval(DayOfWeek.FRIDAY, "17:00", "19:00"));
    }

    @Test
    void touchingWindowsAreAllowed() {
        service.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.MONDAY, "16:00", "18:00"),
                        window(DayOfWeek.MONDAY, "18:00", "20:00")),
                List.of(), List.of(window(DayOfWeek.MONDAY, "20:00", "21:00"))));

        assertThat(service.offeredHours(teacherId))
                .containsExactly(interval(DayOfWeek.MONDAY, "16:00", "20:00"));
    }

    @Test
    void reportsEveryInvalidWindowAndSavesNothing() {
        WeekInput week = new WeekInput(
                List.of(window(DayOfWeek.MONDAY, "16:00", "19:00"),
                        window(DayOfWeek.MONDAY, "18:00", "20:00"),
                        window(DayOfWeek.TUESDAY, "17:10", "19:00"),
                        window(DayOfWeek.WEDNESDAY, "19:00", "18:00")),
                List.of(),
                List.of(window(DayOfWeek.MONDAY, "19:30", "21:00")));

        assertThat(problemsOf(() -> service.replaceWeek(teacherId, week))).containsExactly(
                new DataProblem("work[2]", ProblemCode.NOT_ON_QUARTER_HOUR),
                new DataProblem("work[3]", ProblemCode.END_NOT_AFTER_START),
                new DataProblem("work[1]", ProblemCode.OVERLAPPING),
                new DataProblem("makeup[0]", ProblemCode.MAKEUP_OVERLAPS_WORK));
        assertThat(service.offeredHours(teacherId)).isEmpty();
    }

    @Test
    void reportsMissingPartsWithTheirPathAndTreatsAMissingListAsEmpty() {
        List<WindowInput> withNull = new ArrayList<>();
        withNull.add(null);
        WeekInput week = new WeekInput(List.of(new WindowInput(null, LocalTime.NOON,
                LocalTime.of(13, 0))), withNull, null);

        assertThat(problemsOf(() -> service.replaceWeek(teacherId, week))).containsExactly(
                new DataProblem("blocked[0]", ProblemCode.REQUIRED),
                new DataProblem("work[0].day", ProblemCode.REQUIRED),
                new DataProblem("schoolRegionId", ProblemCode.REQUIRED));
    }

    @Test
    void spareHoursMayNotOverlapTheTutoringSchool() {
        WeekInput week = new WeekInput(
                List.of(window(DayOfWeek.MONDAY, "16:00", "18:00")),
                List.of(window(DayOfWeek.SATURDAY, "10:00", "14:00")),
                List.of(window(DayOfWeek.SATURDAY, "13:00", "15:00"),
                        window(DayOfWeek.SATURDAY, "15:00", "16:00")), regionId("Κυψέλη"));

        assertThat(problemsOf(() -> service.replaceWeek(teacherId, week))).containsExactly(
                new DataProblem("makeup[0]", ProblemCode.MAKEUP_OVERLAPS_BLOCKED));
    }

    @Test
    void theLastWindowOfTheDayEndsAt2345NotAtMidnight() {
        WeekInput toMidnight = new WeekInput(
                List.of(window(DayOfWeek.FRIDAY, "22:00", "00:00")), List.of(), List.of());
        service.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.FRIDAY, "22:00", "23:45")), List.of(), List.of()));

        assertThat(service.offeredHours(teacherId))
                .containsExactly(interval(DayOfWeek.FRIDAY, "22:00", "23:45"));
        assertThat(problemsOf(() -> service.replaceWeek(teacherId, toMidnight)))
                .containsExactly(new DataProblem("work[0]", ProblemCode.END_NOT_AFTER_START));
    }

    @Test
    void nullArgumentsAreProgrammingErrors() {
        assertThatThrownBy(() -> service.replaceWeek(teacherId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.schoolHours(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.schoolRegion(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.offeredHours(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void anUnknownTeacherIsNotFound() {
        WeekInput week = new WeekInput(List.of(), List.of(), List.of());

        assertThatThrownBy(() -> service.replaceWeek(-1L, week))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void keepsTheSchoolsHoursAndRegion() {
        Long kypseli = regionId("Κυψέλη");
        service.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00")),
                List.of(window(DayOfWeek.TUESDAY, "18:00", "19:00")), List.of(), kypseli));

        assertThat(service.schoolHours(teacherId))
                .containsExactly(interval(DayOfWeek.TUESDAY, "18:00", "19:00"));
        assertThat(service.schoolRegion(teacherId))
                .contains(new RegionOption(kypseli, "Κυψέλη"));
    }

    @Test
    void aWeekWithoutSchoolHoursClearsTheSchoolsRegion() {
        service.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00")),
                List.of(window(DayOfWeek.TUESDAY, "18:00", "19:00")), List.of(),
                regionId("Κυψέλη")));
        // The region is ignored without school hours: the teacher left the school.
        service.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00")), List.of(), List.of(),
                regionId("Γαλάτσι")));

        assertThat(service.schoolHours(teacherId)).isEmpty();
        assertThat(service.schoolRegion(teacherId)).isEqualTo(Optional.empty());
    }

    @Test
    void schoolHoursNeedAKnownRegion() {
        List<WindowInput> work = List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00"));
        List<WindowInput> school = List.of(window(DayOfWeek.TUESDAY, "18:00", "19:00"));
        WeekInput withoutRegion = new WeekInput(work, school, List.of());
        WeekInput unknownRegion = new WeekInput(work, school, List.of(), -1L);

        assertThat(problemsOf(() -> service.replaceWeek(teacherId, withoutRegion)))
                .containsExactly(new DataProblem("schoolRegionId", ProblemCode.REQUIRED));
        assertThat(problemsOf(() -> service.replaceWeek(teacherId, unknownRegion)))
                .containsExactly(new DataProblem("schoolRegionId", ProblemCode.UNKNOWN_REGION));
        assertThat(service.offeredHours(teacherId)).isEmpty();
    }
}
