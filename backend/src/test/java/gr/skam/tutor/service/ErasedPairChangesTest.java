package gr.skam.tutor.service;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** A pair that lost a student (GDPR) no longer shows a group size: rebuilding says it. */
@DataJpaTest
@Import(ServiceTestConfig.class)
class ErasedPairChangesTest {

    private final ActiveTimetableFixtures timetables;
    private final StudentService students;
    private final TimetableService service;
    private final TestEntityManager entityManager;

    ErasedPairChangesTest(ActiveTimetableFixtures timetables, StudentService students,
            TimetableService service, TestEntityManager entityManager) {
        this.timetables = timetables;
        this.students = students;
        this.service = service;
        this.entityManager = entityManager;
    }

    @Test
    void aPairThatLostAStudentShowsNoChangedLength() {
        Active active = timetables.activateTwo("erased-pair@example.gr", GroupPreference.GROUP);

        students.delete(active.teacherId(), active.anna());
        // The database deletes the seat (on delete cascade): read the timetable from it.
        entityManager.flush();
        entityManager.clear();

        Timetable timetable = service.active(active.teacherId()).orElseThrow();
        assertThat(timetable.needsRebuild()).isTrue();
        assertThat(timetable.changes()).isEmpty();
    }
}
