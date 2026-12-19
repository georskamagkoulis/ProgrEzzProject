package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.TravelTimeInput;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.engine.Course;
import gr.skam.tutor.engine.GroupChoice;
import gr.skam.tutor.engine.Learner;
import gr.skam.tutor.engine.RegionTrip;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.engine.School;
import gr.skam.tutor.engine.TravelMatrix;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.GroupPreference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(ServiceTestConfig.class)
class ScheduleProblemLoaderTest {

    private final ScheduleProblemLoader loader;
    private final StudentFixtures fixtures;
    private final LessonSetupService lessons;
    private final TravelService travel;
    private final StudentService students;

    private Long teacherId;
    private Long subjectId;

    ScheduleProblemLoaderTest(ScheduleProblemLoader loader, StudentFixtures fixtures,
            LessonSetupService lessons, TravelService travel, StudentService students) {
        this.loader = loader;
        this.fixtures = fixtures;
        this.lessons = lessons;
        this.travel = travel;
        this.students = students;
    }

    @BeforeEach
    void setUpTeacher() {
        teacherId = fixtures.teacher("maria@example.gr");
        fixtures.standardSetup(teacherId);
        subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
    }

    private static WeekWindow window(DayOfWeek day, int startHour, int endHour) {
        return new WeekWindow(day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }

    @Test
    void theTeachersWeekAndLessonLengthsReachTheEngine() {
        ScheduleProblem problem = loader.load(teacherId);

        // Tuesday 16:00-21:00 minus the school's 18:00-19:00, and Thursday 17:00-20:00.
        assertThat(problem.offeredHours()).containsExactly(
                window(DayOfWeek.TUESDAY, 16, 18), window(DayOfWeek.TUESDAY, 19, 21),
                window(DayOfWeek.THURSDAY, 17, 20));
        assertThat(problem.lessonMinutesByGroupSize()).containsExactly(60, 90);
        assertThat(problem.learners()).isEmpty();
        assertThat(problem.school()).contains(new School(fixtures.regionId("Γαλάτσι"),
                List.of(window(DayOfWeek.TUESDAY, 18, 19))));
    }

    @Test
    void aTeacherWithoutSchoolHoursHasNoSchoolOnTheRoute() {
        fixtures.leaveTheSchool(teacherId);

        ScheduleProblem problem = loader.load(teacherId);

        assertThat(problem.school()).isEmpty();
        assertThat(problem.offeredHours()).containsExactly(window(DayOfWeek.TUESDAY, 16, 21),
                window(DayOfWeek.THURSDAY, 17, 20));
    }

    @Test
    void studentsReachTheEngineWithoutNamesInIdOrder() {
        Long nikos = fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr");
        Long eleni = fixtures.studentTaking(teacherId, subjectId, "eleni@example.gr");

        assertThat(loader.load(teacherId).learners()).containsExactly(
                new Learner(nikos, "LYK_C", true, fixtures.regionId("Γαλάτσι"),
                        List.of(new Course(subjectId, 2, GroupChoice.EITHER)),
                        List.of(window(DayOfWeek.TUESDAY, 16, 18))),
                new Learner(eleni, "LYK_C", true, fixtures.regionId("Γαλάτσι"),
                        List.of(new Course(subjectId, 2, GroupChoice.EITHER)),
                        List.of(window(DayOfWeek.TUESDAY, 16, 18))));
    }

    @Test
    void travelTimesReachTheEngineInBothDirections() {
        Long galatsi = fixtures.regionId("Γαλάτσι");
        Long heraklion = fixtures.regionId("Νέο Ηράκλειο");
        fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr", "Γαλάτσι");
        fixtures.studentTaking(teacherId, subjectId, "eleni@example.gr", "Νέο Ηράκλειο");
        travel.replaceTravelTimes(teacherId, new TravelTimesInput(List.of(
                new TravelTimeInput(heraklion, galatsi, 20))));

        ScheduleProblem problem = loader.load(teacherId);

        assertThat(problem.travel()).isEqualTo(new TravelMatrix(List.of(
                new RegionTrip(galatsi, heraklion, 20))));
    }

    /** Without the student of Νέο Ηράκλειο, the missing travel time there does not matter. */
    @Test
    void onlyTheStudentsAskedForReachTheEngine() {
        Long nikos = fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr", "Γαλάτσι");
        fixtures.studentTaking(teacherId, subjectId, "eleni@example.gr", "Νέο Ηράκλειο");

        assertThat(loader.load(teacherId, Set.of(nikos)).learners())
                .extracting(Learner::id)
                .containsExactly(nikos);
    }

    @Test
    void aMissingTravelTimeIsRefusedByTheEngine() {
        fixtures.studentTaking(teacherId, subjectId, "nikos@example.gr", "Γαλάτσι");
        fixtures.studentTaking(teacherId, subjectId, "eleni@example.gr", "Νέο Ηράκλειο");

        assertThatThrownBy(() -> loader.load(teacherId))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void eachGroupPreferenceBecomesTheEngineChoiceOfTheSameMeaning() {
        Long latin = lessons.addSubject(teacherId, new SubjectInput("Λατινικά"));
        Long history = lessons.addSubject(teacherId, new SubjectInput("Ιστορία"));
        StudentInput anyStudent = fixtures.student("Νίκος", "nikos@example.gr", subjectId);
        students.register(teacherId, new StudentInput(anyStudent.fullName(),
                anyStudent.email(), anyStudent.grade(), anyStudent.regionId(), List.of(
                        new EnrollmentInput(subjectId, 1, GroupPreference.ALONE),
                        new EnrollmentInput(latin, 1, GroupPreference.GROUP),
                        new EnrollmentInput(history, 1, GroupPreference.EITHER)),
                anyStudent.preferences(), List.of()));

        assertThat(loader.load(teacherId).learners().getFirst().courses())
                .extracting(Course::grouping)
                .containsExactly(GroupChoice.ALONE, GroupChoice.GROUP, GroupChoice.EITHER);
    }

    @Test
    void aNullTeacherIsAProgrammingError() {
        assertThatThrownBy(() -> loader.load(null)).isInstanceOf(NullPointerException.class);
    }
}
