package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.Trade;
import gr.skam.tutor.exception.TimetablesChangedException;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * "One more" on committed data, with no transaction of the test around it: the build is read
 * in a transaction of its own (its lessons are lazy, so without one the read would fail), and
 * the check that the build did not change sees what other requests committed meanwhile.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedAlternativesTest {

    private static final String EMAIL = "committed-alternatives@example.gr";

    private final ScheduleService schedules;
    private final TimetableDrafts drafts;
    private final StudentFixtures fixtures;
    private final StudentService students;
    private final TeacherRepository teacherRecords;

    private Long teacherId;
    private List<Long> studentIds;

    CommittedAlternativesTest(ScheduleService schedules, TimetableDrafts drafts,
            StudentFixtures fixtures, StudentService students, TeacherRepository teacherRecords) {
        this.schedules = schedules;
        this.drafts = drafts;
        this.fixtures = fixtures;
        this.students = students;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void buildForThreeStudents() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        fixtures.standardSetup(teacherId);
        studentIds = FourChoiceStudents.register(students, teacherId,
                fixtures.subject(teacherId, "Αρχαία"), fixtures.regionId("Γαλάτσι"));
        schedules.generate(teacherId);
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    @Test
    void oneMoreReadsTheBuildAndJoinsIt() {
        Alternative another = schedules.another(teacherId).orElseThrow();

        assertThat(another.pays()).isEqualTo(new Trade(0, 0, 9, 0));
        assertThat(drafts.latestBuild(teacherId).ids()).hasSize(4)
                .endsWith(another.timetable().id());
    }

    /** Two presses of "one more": the second solves the same build, and loses. */
    @Test
    void theSecondOfTwoAlternativesOfTheSameBuildIsNotSaved() {
        TimetableDrafts.Build read = drafts.latestBuild(teacherId);
        List<Long> before = read.ids();
        schedules.another(teacherId).orElseThrow();

        assertThatThrownBy(() -> drafts.addAlternative(teacherId, read,
                read.schedules().getLast()))
                .isInstanceOf(TimetablesChangedException.class);
        assertThat(drafts.latestBuild(teacherId).ids()).hasSize(before.size() + 1);
    }

    /** Erasing a student (GDPR) took a lesson out of the best timetable, in the database. */
    @Test
    void oneMoreAfterADeletionTookLessonsOutOfTheBestIsRefused() {
        students.delete(teacherId, studentIds.getLast());

        assertThatThrownBy(() -> schedules.another(teacherId))
                .isInstanceOf(TimetablesChangedException.class);
    }
}
