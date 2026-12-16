package gr.skam.tutor.devdata;

import java.time.DayOfWeek;
import java.time.LocalTime;

import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.repository.TeacherRepository;
import gr.skam.tutor.service.ReadinessService;
import gr.skam.tutor.service.ScheduleService;
import gr.skam.tutor.service.StudentService;
import gr.skam.tutor.service.WeekService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the whole application with the dev profile, the way
 * {@code mvn spring-boot:run -Dspring-boot.run.profiles=dev} does, and checks what it loaded.
 *
 * <p>The database is pinned to its own in-memory H2. Test properties beat environment
 * variables, so in CI, where {@code SPRING_DATASOURCE_URL} points to PostgreSQL, this test
 * still runs on H2 and leaves nothing behind in the shared database.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tutor-dev-data;MODE=PostgreSQL;"
                + "DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password="})
@ActiveProfiles("dev")
class DevDataTest {

    private final TeacherRepository teacherRecords;
    private final ReadinessService readiness;
    private final StudentService students;
    private final WeekService weeks;
    private final ScheduleService schedules;

    DevDataTest(TeacherRepository teacherRecords, ReadinessService readiness,
            StudentService students, WeekService weeks, ScheduleService schedules) {
        this.teacherRecords = teacherRecords;
        this.readiness = readiness;
        this.students = students;
        this.weeks = weeks;
        this.schedules = schedules;
    }

    private Long devTeacherId() {
        return teacherRecords.findByEmail(Emails.normalize(DevData.TEACHER_EMAIL))
                .orElseThrow()
                .getId();
    }

    @Test
    void theDevTeacherIsReadyForTheEngine() {
        assertThat(readiness.check(devTeacherId()).isReady()).isTrue();
    }

    @Test
    void theDevTeacherHasEightStudentsFromFiveDifferentGrades() {
        assertThat(students.list(devTeacherId()))
                .hasSize(8)
                .extracting(StudentSummary::grade)
                .contains(Grade.GYM_B, Grade.GYM_C, Grade.LYK_A, Grade.LYK_B, Grade.LYK_C);
    }

    @Test
    void theStudentsLiveInFiveRegions() {
        assertThat(students.list(devTeacherId()))
                .extracting(StudentSummary::region)
                .containsOnly("Γαλάτσι", "Πατήσια", "Κυψέλη", "Νέα Ιωνία", "Νέο Ηράκλειο")
                .hasSize(8);
    }

    @Test
    void theOfferedHoursAreTheWorkingHoursMinusTheTutoringSchool() {
        assertThat(weeks.offeredHours(devTeacherId())).containsExactly(
                interval(DayOfWeek.MONDAY, 15, 17),
                interval(DayOfWeek.MONDAY, 19, 21),
                interval(DayOfWeek.TUESDAY, 15, 21),
                interval(DayOfWeek.WEDNESDAY, 15, 17),
                interval(DayOfWeek.WEDNESDAY, 20, 21),
                interval(DayOfWeek.THURSDAY, 15, 21),
                interval(DayOfWeek.FRIDAY, 15, 20),
                interval(DayOfWeek.SATURDAY, 12, 14));
    }

    /** The engine fits every dev student's lessons and proves the timetable best. */
    @Test
    void theDevTimetablePlacesEveryLessonAndIsProvenBest() {
        Timetable timetable = schedules.generate(devTeacherId()).best();

        assertThat(timetable.gaps()).isEmpty();
        assertThat(timetable.provenBest()).isTrue();
    }

    /**
     * The first weight: Νίκος and Κατερίνα, same grade, both want Αρχαία twice a week in a
     * group and share their preferred hours, so both lessons are together.
     */
    @Test
    void theTwoStudentsWhoWantAGroupHaveAncientGreekTogether() {
        Timetable timetable = schedules.generate(devTeacherId()).best();

        assertThat(timetable.lessons())
                .filteredOn(lesson -> lesson.students().size() > 1)
                .hasSize(2)
                .allSatisfy(lesson -> assertThat(lesson.students())
                        .extracting(TimetableSeat::fullName)
                        .containsExactlyInAnyOrder("Νίκος Βασιλείου", "Κατερίνα Γεωργίου"));
    }

    private static WeeklyInterval interval(DayOfWeek day, int startHour, int endHour) {
        return new WeeklyInterval(day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }
}
