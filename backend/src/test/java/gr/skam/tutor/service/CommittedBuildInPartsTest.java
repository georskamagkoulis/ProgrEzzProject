package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The button in parts on committed data, as the app sees it: the best is saved and handed
 * over before the alternatives, and the saved build is read again with today's names. The
 * three students of {@link FourChoiceStudents} give a best and two alternatives.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedBuildInPartsTest {

    private static final String EMAIL = "committed-parts@example.gr";

    private final ScheduleService schedules;
    private final SavedBuilds saved;
    private final StudentFixtures fixtures;
    private final StudentService students;
    private final TeacherRepository teacherRecords;

    private Long teacherId;
    private List<Long> studentIds;

    CommittedBuildInPartsTest(ScheduleService schedules, SavedBuilds saved,
            StudentFixtures fixtures, StudentService students, TeacherRepository teacherRecords) {
        this.schedules = schedules;
        this.saved = saved;
        this.fixtures = fixtures;
        this.students = students;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void setUpThreeStudents() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        fixtures.standardSetup(teacherId);
        studentIds = FourChoiceStudents.register(students, teacherId,
                fixtures.subject(teacherId, "Αρχαία"), fixtures.regionId("Γαλάτσι"));
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    /** The app shows the best while the engine still looks for the alternatives. */
    @Test
    void theButtonHandsOverTheBestFirstAndThenEachAlternative() {
        List<TimetableChoices> parts = new ArrayList<>();
        List<Integer> savedMeanwhile = new ArrayList<>();

        TimetableChoices last = schedules.generate(teacherId, part -> {
            parts.add(part);
            savedMeanwhile.add(latest(Optional.of(part.best().id())).alternatives().size());
        });

        assertThat(parts).extracting(part -> part.alternatives().size())
                .containsExactly(0, 1, 2);
        assertThat(savedMeanwhile).containsExactly(0, 1, 2);
        assertThat(latest(Optional.empty())).isEqualTo(last);
    }

    /** Erasing a student reaches the build shown at once: no name stays behind. */
    @Test
    void theSavedBuildIsReadWithTodaysStudents() {
        TimetableChoices built = schedules.generate(teacherId);

        students.delete(teacherId, studentIds.getFirst());

        TimetableChoices now = latest(Optional.of(built.best().id()));
        assertThat(now.best().needsRebuild()).isTrue();
        assertThat(now.best().lessons()).flatExtracting(TimetableLesson::students)
                .extracting(TimetableSeat::fullName)
                .containsOnly("Νίκος", "Ελένη");
        assertThat(saved.latest(teacherId, Optional.of(-1L), List.of())).isEmpty();
    }

    private TimetableChoices latest(Optional<Long> bestId) {
        return saved.latest(teacherId, bestId, List.of()).orElseThrow();
    }
}
