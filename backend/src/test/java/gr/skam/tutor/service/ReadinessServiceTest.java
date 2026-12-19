package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import gr.skam.tutor.dto.DurationInput;
import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.PreferenceIssue;
import gr.skam.tutor.dto.ReadinessReport;
import gr.skam.tutor.dto.RegionPair;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.TravelTimeInput;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.ProblemCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.StudentFixtures.window;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@Import(ServiceTestConfig.class)
class ReadinessServiceTest {

    private final ReadinessService service;
    private final WeekService weeks;
    private final LessonSetupService lessons;
    private final TravelService travel;
    private final StudentFixtures fixtures;

    private Long teacherId;
    private Long maths;

    ReadinessServiceTest(ReadinessService service, WeekService weeks, LessonSetupService lessons,
            TravelService travel, StudentFixtures fixtures) {
        this.service = service;
        this.weeks = weeks;
        this.lessons = lessons;
        this.travel = travel;
        this.fixtures = fixtures;
    }

    @BeforeEach
    void setUpTeacher() {
        teacherId = fixtures.teacher("maria@example.gr");
        maths = lessons.addSubject(teacherId, new SubjectInput("Μαθηματικά"));
    }

    private static WeeklyInterval interval(DayOfWeek day, String start, String end) {
        return new WeeklyInterval(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    private void timeAllPairs() {
        travel.replaceTravelTimes(teacherId, new TravelTimesInput(List.of(new TravelTimeInput(
                fixtures.regionId("Γαλάτσι"), fixtures.regionId("Πατήσια"), 15))));
    }

    @Test
    void aNewTeacherIsMissingTheWeekAndTheLessonLengths() {
        ReadinessReport report = service.check(teacherId);

        assertThat(report.weekMissing()).isTrue();
        assertThat(report.durationsMissing()).isTrue();
        assertThat(report.isReady()).isFalse();
    }

    @Test
    void aCompleteSetupIsReady() {
        fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        fixtures.studentTaking(teacherId, maths, "petros@example.gr", "Πατήσια");
        timeAllPairs();

        assertThat(service.check(teacherId).isReady()).isTrue();
    }

    @Test
    void listsPreferencesLeftOutsideAfterTheWeekChangesWithoutDeletingThem() {
        Long anna = fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.THURSDAY, "17:00", "20:00")), List.of(), List.of()));

        assertThat(service.check(teacherId).isReady()).isFalse();
        assertThat(service.check(teacherId).isReadyForAWeek()).isTrue();
        assertThat(service.check(teacherId).preferences()).containsExactly(
                new PreferenceIssue(anna, "Μαθητής anna@example.gr", 1,
                        interval(DayOfWeek.TUESDAY, "16:00", "18:00"),
                        ProblemCode.OUTSIDE_OFFERED_HOURS));
    }

    @Test
    void listsPreferencesThatBecameShorterThanALesson() {
        Long anna = fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        lessons.replaceDurations(teacherId, new DurationsInput(List.of(
                new DurationInput(1, 150))));

        assertThat(service.check(teacherId).preferences()).extracting(
                PreferenceIssue::studentId, PreferenceIssue::reason)
                .containsExactly(tuple(anna,
                        ProblemCode.SHORTER_THAN_LESSON));
    }

    @Test
    void listsTheRegionPairsOfStudentsThatHaveNoTravelTime() {
        fixtures.studentTaking(teacherId, maths, "anna@example.gr", "Πατήσια");
        fixtures.studentTaking(teacherId, maths, "eleni@example.gr", "Γαλάτσι");
        fixtures.studentTaking(teacherId, maths, "petros@example.gr", "Γαλάτσι");
        fixtures.studentTaking(teacherId, maths, "zoi@example.gr", "Κυψέλη");
        timeAllPairs();

        assertThat(service.check(teacherId).missingTravelTimes()).containsExactly(
                new RegionPair("Γαλάτσι", "Κυψέλη"), new RegionPair("Κυψέλη", "Πατήσια"));
    }

    @Test
    void listsTheTripsToASchoolWhereNoStudentLives() {
        fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        fixtures.studentTaking(teacherId, maths, "petros@example.gr", "Πατήσια");
        timeAllPairs();
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00")),
                List.of(window(DayOfWeek.TUESDAY, "18:00", "19:00")), List.of(),
                fixtures.regionId("Κυψέλη")));

        assertThat(service.check(teacherId).missingTravelTimes()).containsExactly(
                new RegionPair("Γαλάτσι", "Κυψέλη"), new RegionPair("Κυψέλη", "Πατήσια"));
    }

    /** Πέτρος lives in a region without travel times; Άννα, alone, is ready. */
    @Test
    void countsOnlyTheStudentsAskedFor() {
        Long anna = fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        Long petros = fixtures.studentTaking(teacherId, maths, "petros@example.gr", "Πατήσια");

        assertThat(service.check(teacherId, Set.of(anna)).isReady()).isTrue();
        assertThat(service.check(teacherId, Set.of(anna, petros)).missingTravelTimes())
                .containsExactly(new RegionPair("Γαλάτσι", "Πατήσια"));
    }

    @Test
    void studentsInOneRegionNeedNoTravelTimes() {
        fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        fixtures.studentTaking(teacherId, maths, "petros@example.gr");

        assertThat(service.check(teacherId).missingTravelTimes()).isEmpty();
    }

    @Test
    void readsNothingOfAnotherTeacher() {
        fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        Long otherTeacher = fixtures.teacher("nikos@example.gr");
        weeks.replaceWeek(otherTeacher, new WeekInput(
                List.of(window(DayOfWeek.FRIDAY, "17:00", "18:00")), List.of(), List.of()));

        assertThat(service.check(otherTeacher).preferences()).isEmpty();
    }
}
