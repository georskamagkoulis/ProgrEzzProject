package gr.skam.tutor.service;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.SetAsideReason;
import gr.skam.tutor.dto.TimetableChoices;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The set-aside locks of a build, shown as the locks are now: one the teacher removed since is
 * gone, from the list and from the conflicts of the others.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class SavedBuildReaderTest {

    private static final long REMOVED_LOCK = 999_999L;

    private final ScheduleService schedules;
    private final SavedBuilds saved;
    private final StudentFixtures fixtures;
    private final StudentService students;
    private final AssistantService assistant;

    SavedBuildReaderTest(ScheduleService schedules, SavedBuilds saved,
            StudentFixtures fixtures, StudentService students, AssistantService assistant) {
        this.schedules = schedules;
        this.saved = saved;
        this.fixtures = fixtures;
        this.students = students;
        this.assistant = assistant;
    }

    @Test
    void aLockRemovedSinceTheBuildIsLeftOut() {
        Long teacherId = fixtures.teacher("maria@example.gr");
        fixtures.standardSetup(teacherId);
        FourChoiceStudents.register(students, teacherId, fixtures.subject(teacherId, "Αρχαία"),
                fixtures.regionId("Γαλάτσι"));
        TimetableChoices built = schedules.generate(teacherId);
        Long kept = assistant.lock(teacherId, built.best().lessons().getFirst().id());

        TimetableChoices shown = saved.latest(teacherId, Optional.empty(), List.of(
                new BuildProgress.SetAside(kept, SetAsideReason.OVERLAP,
                        List.of(REMOVED_LOCK)),
                new BuildProgress.SetAside(REMOVED_LOCK, SetAsideReason.OVERLAP,
                        List.of(kept)))).orElseThrow();

        assertThat(shown.setAsideLocks()).singleElement().satisfies(lock -> {
            assertThat(lock.lock().id()).isEqualTo(kept);
            assertThat(lock.conflictsWithLockIds()).isEmpty();
        });
        assertThat(shown.setAsideLocks()).extracting(SetAsideLock::reason)
                .containsExactly(SetAsideReason.OVERLAP);
    }
}
