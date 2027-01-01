package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.Trade;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.TimetablesChangedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The button with its alternatives, and "one more", on the three students of
 * {@link FourChoiceStudents}: the best gives everyone their first choice,
 * the alternatives the second (3 steps), the third (6) and, asked for, the fourth (9).
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class AlternativesServiceTest {

    private final ScheduleService schedules;
    private final TimetableService timetables;
    private final StudentFixtures fixtures;
    private final StudentService students;
    private final TimetableDrafts drafts;

    private Long teacherId;

    AlternativesServiceTest(ScheduleService schedules, TimetableService timetables,
            StudentFixtures fixtures, StudentService students, TimetableDrafts drafts) {
        this.schedules = schedules;
        this.timetables = timetables;
        this.fixtures = fixtures;
        this.students = students;
        this.drafts = drafts;
    }

    @BeforeEach
    void setUpThreeStudents() {
        teacherId = fixtures.teacher("maria@example.gr");
        fixtures.standardSetup(teacherId);
        FourChoiceStudents.register(students, teacherId, fixtures.subject(teacherId, "Αρχαία"),
                fixtures.regionId("Γαλάτσι"));
    }

    /** "Host day hour", for example "Άννα TUESDAY 16", by host name. */
    private static List<String> lessonsOf(Timetable timetable) {
        return timetable.lessons().stream()
                .map(lesson -> lesson.host() + " " + lesson.day() + " "
                        + lesson.start().getHour())
                .sorted()
                .toList();
    }

    @Test
    void theButtonGivesTheBestAndTwoAlternativesWithWhatTheyPay() {
        TimetableChoices choices = schedules.generate(teacherId);

        assertThat(lessonsOf(choices.best()))
                .containsExactly("Άννα TUESDAY 16", "Ελένη THURSDAY 19", "Νίκος TUESDAY 17");
        assertThat(choices.alternatives()).extracting(Alternative::pays)
                .containsExactly(new Trade(0, 0, 3, 0), new Trade(0, 0, 6, 0));
        assertThat(lessonsOf(choices.alternatives().get(0).timetable()))
                .containsExactly("Άννα TUESDAY 19", "Ελένη THURSDAY 17", "Νίκος TUESDAY 20");
        assertThat(lessonsOf(choices.alternatives().get(1).timetable()))
                .containsExactly("Άννα THURSDAY 17", "Ελένη TUESDAY 16", "Νίκος THURSDAY 18");
        assertThat(choices.alternatives()).extracting(alternative -> alternative.timetable().id())
                .doesNotContain(choices.best().id())
                .doesNotHaveDuplicates();
    }

    @Test
    void oneMoreDiffersFromTheWholeBuildAndCanBeMadeActive() {
        schedules.generate(teacherId);

        Alternative another = schedules.another(teacherId).orElseThrow();

        assertThat(another.pays()).isEqualTo(new Trade(0, 0, 9, 0));
        assertThat(lessonsOf(another.timetable()))
                .containsExactly("Άννα TUESDAY 20", "Ελένη TUESDAY 17", "Νίκος TUESDAY 19");
        timetables.activate(teacherId, another.timetable().id());
        assertThat(timetables.active(teacherId)).contains(another.timetable());
    }

    /** The fourth alternative joined the build: a fifth would need a fifth choice. */
    @Test
    void oneMoreIsEmptyWhenNoOtherTimetableDiffersEnough() {
        schedules.generate(teacherId);
        schedules.another(teacherId).orElseThrow();

        assertThat(schedules.another(teacherId)).isEmpty();
    }

    /** A new press of the button, or another "one more", came first while the solver ran. */
    @Test
    void anAlternativeOfABuildThatChangedIsNotSaved() {
        schedules.generate(teacherId);
        TimetableDrafts.Build read = drafts.latestBuild(teacherId);
        schedules.generate(teacherId);

        assertThatThrownBy(() -> drafts.addAlternative(teacherId, read,
                read.schedules().get(1)))
                .isInstanceOf(TimetablesChangedException.class);
    }

    @Test
    void oneMoreNeedsABuild() {
        Long otherTeacher = fixtures.teacher("other@example.gr");
        schedules.generate(teacherId);

        assertThatThrownBy(() -> schedules.another(otherTeacher))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> schedules.another(null))
                .isInstanceOf(NullPointerException.class);
    }

}
