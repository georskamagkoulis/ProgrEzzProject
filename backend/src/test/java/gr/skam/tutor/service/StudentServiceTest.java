package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.Enrollment;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.TimePreference;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ServiceTestConfig.problemsOf;
import static gr.skam.tutor.service.StudentFixtures.window;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@Import(ServiceTestConfig.class)
class StudentServiceTest {

    private final StudentService service;
    private final LessonSetupService lessons;
    private final WeekService weeks;
    private final StudentFixtures fixtures;
    private final StudentRepository repository;

    private Long teacherId;
    private Long ancientGreek;
    private Long maths;

    StudentServiceTest(StudentService service, LessonSetupService lessons, WeekService weeks,
            StudentFixtures fixtures,
            StudentRepository repository) {
        this.service = service;
        this.lessons = lessons;
        this.weeks = weeks;
        this.fixtures = fixtures;
        this.repository = repository;
    }

    @BeforeEach
    void setUpTeacher() {
        teacherId = fixtures.teacher("maria@example.gr");
        fixtures.standardSetup(teacherId);
        ancientGreek = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        maths = lessons.addSubject(teacherId, new SubjectInput("Μαθηματικά"));
    }

    private static WeeklyInterval interval(DayOfWeek day, String start, String end) {
        return new WeeklyInterval(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    @Test
    void registersTheStudentWithSubjectsAndPreferencesInListOrder() {
        StudentInput input = new StudentInput(" Άννα Γεωργίου ", "Anna@Example.gr",
                Grade.LYK_B, fixtures.regionId("Πατήσια"),
                List.of(new EnrollmentInput(maths, 2, GroupPreference.ALONE),
                        new EnrollmentInput(ancientGreek, 1, GroupPreference.GROUP)),
                List.of(window(DayOfWeek.THURSDAY, "17:00", "18:00"),
                        window(DayOfWeek.TUESDAY, "19:00", "21:00")), List.of());

        Student saved = repository.findById(service.register(teacherId, input)).orElseThrow();

        assertThat(saved.getContact().fullName()).isEqualTo("Άννα Γεωργίου");
        assertThat(saved.getContact().email()).isEqualTo("anna@example.gr");
        assertThat(saved.getCreatedAt()).isEqualTo(ServiceTestConfig.NOW);
        assertThat(saved.getEnrollments()).extracting(Enrollment::getLessonsPerWeek)
                .containsExactlyInAnyOrder(2, 1);
        assertThat(saved.getPreferences())
                .extracting(TimePreference::getPriority, TimePreference::getInterval)
                .containsExactly(
                        tuple(1,
                                interval(DayOfWeek.THURSDAY, "17:00", "18:00")),
                        tuple(2,
                                interval(DayOfWeek.TUESDAY, "19:00", "21:00")));
    }

    @Test
    void reportsEveryProblemAtOnceAndSavesNothing() {
        fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        Long otherTeacher = fixtures.teacher("nikos@example.gr");
        Long othersSubject = lessons.addSubject(otherTeacher, new SubjectInput("Χημεία"));
        StudentInput input = new StudentInput("Άννα Δεύτερη", "ANNA@example.gr", Grade.GYM_C,
                -1L,
                List.of(new EnrollmentInput(othersSubject, 1, GroupPreference.EITHER),
                        new EnrollmentInput(maths, 1, GroupPreference.EITHER),
                        new EnrollmentInput(maths, 6, GroupPreference.EITHER)),
                List.of(window(DayOfWeek.TUESDAY, "17:00", "19:00"),
                        window(DayOfWeek.THURSDAY, "17:00", "17:30"),
                        window(DayOfWeek.THURSDAY, "17:15", "18:30"),
                        window(DayOfWeek.FRIDAY, "17:00", "17:20")), List.of());

        assertThat(problemsOf(() -> service.register(teacherId, input))).containsExactly(
                new DataProblem("enrollments[2].lessonsPerWeek", ProblemCode.OUT_OF_RANGE),
                new DataProblem("email", ProblemCode.DUPLICATE),
                new DataProblem("regionId", ProblemCode.UNKNOWN_REGION),
                new DataProblem("enrollments[0].subjectId", ProblemCode.UNKNOWN_SUBJECT),
                new DataProblem("enrollments[2].subjectId", ProblemCode.DUPLICATE),
                new DataProblem("preferences[3]", ProblemCode.NOT_ON_QUARTER_HOUR),
                new DataProblem("preferences[2]", ProblemCode.OVERLAPPING),
                new DataProblem("preferences[0]", ProblemCode.OUTSIDE_OFFERED_HOURS),
                new DataProblem("preferences[1]", ProblemCode.SHORTER_THAN_LESSON));
        assertThat(service.list(teacherId)).hasSize(1);
    }

    @Test
    void theSameEmailMayBelongToStudentsOfDifferentTeachers() {
        fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        Long otherTeacher = fixtures.teacher("nikos@example.gr");
        Long chemistry = lessons.addSubject(otherTeacher, new SubjectInput("Χημεία"));

        assertThat(fixtures.studentTaking(otherTeacher, chemistry, "anna@example.gr"))
                .isNotNull();
    }

    @Test
    void listsStudentsInGreekOrder() {
        service.register(teacherId, fixtures.student("Ζωή", "zoi@example.gr", maths));
        service.register(teacherId, fixtures.student("Άννα", "anna@example.gr", maths));
        service.register(teacherId, fixtures.student("Αθηνά", "athina@example.gr", maths));

        assertThat(service.list(teacherId)).extracting(StudentSummary::fullName)
                .containsExactly("Αθηνά", "Άννα", "Ζωή");
        assertThat(service.list(teacherId)).first()
                .extracting(StudentSummary::grade, StudentSummary::region)
                .containsExactly(Grade.LYK_C, "Γαλάτσι");
    }

    @Test
    void everyPreferenceIsOutsideWhenTheTeacherOffersNoHours() {
        Long newTeacher = fixtures.teacher("nikos@example.gr");
        Long physics = lessons.addSubject(newTeacher, new SubjectInput("Φυσική"));
        StudentInput input = new StudentInput("Άννα", "anna@example.gr", Grade.LYK_A,
                fixtures.regionId("Γαλάτσι"),
                List.of(new EnrollmentInput(physics, 1, GroupPreference.EITHER)),
                List.of(window(DayOfWeek.MONDAY, "17:00", "18:00"),
                        window(DayOfWeek.FRIDAY, "17:00", "18:00")), List.of());

        assertThat(problemsOf(() -> service.register(newTeacher, input))).containsExactly(
                new DataProblem("preferences[0]", ProblemCode.OUTSIDE_OFFERED_HOURS),
                new DataProblem("preferences[1]", ProblemCode.OUTSIDE_OFFERED_HOURS));
    }

    @Test
    void beforeLessonLengthsAreSetOnlyTheHoursAreChecked() {
        Long newTeacher = fixtures.teacher("nikos@example.gr");
        Long physics = lessons.addSubject(newTeacher, new SubjectInput("Φυσική"));
        weeks.replaceWeek(newTeacher, new WeekInput(
                List.of(window(DayOfWeek.MONDAY, "17:00", "20:00")), List.of(), List.of()));

        Long anna = service.register(newTeacher, new StudentInput("Άννα", "anna@example.gr",
                Grade.LYK_A, fixtures.regionId("Γαλάτσι"),
                List.of(new EnrollmentInput(physics, 1, GroupPreference.EITHER)),
                List.of(window(DayOfWeek.MONDAY, "17:00", "17:15")), List.of()));

        assertThat(anna).isNotNull();
    }

    @Test
    void aPreferenceMayCrossTheJoinOfTwoTouchingWorkWindows() {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.MONDAY, "16:00", "18:00"),
                        window(DayOfWeek.MONDAY, "18:00", "20:00"),
                        window(DayOfWeek.SUNDAY, "22:00", "23:45")),
                List.of(), List.of()));
        StudentInput input = new StudentInput("Άννα", "anna@example.gr", Grade.LYK_A,
                fixtures.regionId("Γαλάτσι"),
                List.of(new EnrollmentInput(maths, 1, GroupPreference.EITHER)),
                List.of(window(DayOfWeek.MONDAY, "17:00", "19:00"),
                        window(DayOfWeek.SUNDAY, "22:30", "23:45")), List.of());

        assertThat(service.register(teacherId, input)).isNotNull();
    }

    /** The spare hours touch at Sunday 12:00, so a window may cross the join. */
    @Test
    void savesWhenTheStudentCouldComeForALessonMadeUp() {
        offerSpareHoursOnSunday();

        Long anna = service.register(teacherId, withMakeup(
                window(DayOfWeek.SUNDAY, "18:00", "19:00"),
                window(DayOfWeek.SUNDAY, "11:00", "13:00")));

        assertThat(repository.findById(anna).orElseThrow().getMakeupWindows())
                .containsExactlyInAnyOrder(interval(DayOfWeek.SUNDAY, "11:00", "13:00"),
                        interval(DayOfWeek.SUNDAY, "18:00", "19:00"));
    }

    /** Tuesday 16:00 is offered for normal lessons, which does not make it a spare hour. */
    @Test
    void reportsWindowsForLessonsMadeUpThatDoNotFit() {
        offerSpareHoursOnSunday();

        assertThat(problemsOf(() -> service.register(teacherId, withMakeup(
                window(DayOfWeek.TUESDAY, "16:00", "17:00"),
                window(DayOfWeek.SUNDAY, "11:00", "11:30"),
                window(DayOfWeek.SUNDAY, "11:15", "12:30"),
                window(DayOfWeek.SUNDAY, "18:00", "18:20"))))).containsExactly(
                        new DataProblem("makeup[3]", ProblemCode.NOT_ON_QUARTER_HOUR),
                        new DataProblem("makeup[2]", ProblemCode.OVERLAPPING),
                        new DataProblem("makeup[0]", ProblemCode.OUTSIDE_SPARE_HOURS),
                        new DataProblem("makeup[1]", ProblemCode.SHORTER_THAN_LESSON));
    }

    /** A spare hour is not offered for normal lessons, so it cannot be a preference. */
    @Test
    void aSpareHourIsNotAPreference() {
        offerSpareHoursOnSunday();
        StudentInput input = new StudentInput("Άννα", "anna@example.gr", Grade.LYK_A,
                fixtures.regionId("Γαλάτσι"),
                List.of(new EnrollmentInput(maths, 1, GroupPreference.EITHER)),
                List.of(window(DayOfWeek.SUNDAY, "11:00", "12:00")), List.of());

        assertThat(problemsOf(() -> service.register(teacherId, input))).containsExactly(
                new DataProblem("preferences[0]", ProblemCode.OUTSIDE_OFFERED_HOURS));
    }

    private void offerSpareHoursOnSunday() {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00")), List.of(),
                List.of(window(DayOfWeek.SUNDAY, "11:00", "12:00"),
                        window(DayOfWeek.SUNDAY, "12:00", "13:00"),
                        window(DayOfWeek.SUNDAY, "18:00", "19:00"))));
    }

    private StudentInput withMakeup(WindowInput... makeup) {
        StudentInput anna = fixtures.student("Άννα", "anna@example.gr", maths);
        return new StudentInput(anna.fullName(), anna.email(), anna.grade(), anna.regionId(),
                anna.enrollments(), anna.preferences(), List.of(makeup));
    }

    @Test
    void nullArgumentsAreProgrammingErrors() {
        StudentInput input = fixtures.student("Άννα", "anna@example.gr", maths);

        assertThatThrownBy(() -> service.register(null, input))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.register(teacherId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.list(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void deletesOnlyTheTeachersOwnStudents() {
        Long anna = fixtures.studentTaking(teacherId, maths, "anna@example.gr");
        Long otherTeacher = fixtures.teacher("nikos@example.gr");

        assertThatThrownBy(() -> service.delete(otherTeacher, anna))
                .isInstanceOf(ResourceNotFoundException.class);
        service.delete(teacherId, anna);

        assertThat(repository.findById(anna)).isEmpty();
    }
}
