package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.List;

import gr.skam.tutor.dto.TimetableChoices;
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
 * A lock the teacher adds once the best is saved, while the engine looks for alternatives,
 * committed as another request would: the build stops and says so, and the best stays.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedChangeDuringBuildTest {

    private static final String EMAIL = "committed-change-during-build@example.gr";

    private final ScheduleService schedules;
    private final StudentFixtures fixtures;
    private final StudentService students;
    private final AssistantService assistant;
    private final TeacherRepository teacherRecords;

    private Long teacherId;

    CommittedChangeDuringBuildTest(ScheduleService schedules, StudentFixtures fixtures,
            StudentService students, AssistantService assistant,
            TeacherRepository teacherRecords) {
        this.schedules = schedules;
        this.fixtures = fixtures;
        this.students = students;
        this.assistant = assistant;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void setUpThreeStudents() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        fixtures.standardSetup(teacherId);
        FourChoiceStudents.register(students, teacherId, fixtures.subject(teacherId, "Αρχαία"),
                fixtures.regionId("Γαλάτσι"));
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    @Test
    void aLockAddedOnceTheBestIsSavedStopsTheBuildBeforeTheAlternatives() {
        List<TimetableChoices> parts = new ArrayList<>();

        assertThatThrownBy(() -> schedules.generate(teacherId, part -> {
            parts.add(part);
            assistant.lock(teacherId, part.best().lessons().getFirst().id());
        })).isInstanceOf(TimetablesChangedException.class);

        assertThat(parts).hasSize(1);
        assertThat(parts.getFirst().alternatives()).isEmpty();
    }
}
