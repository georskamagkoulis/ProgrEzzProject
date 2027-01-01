package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.Score;
import gr.skam.tutor.engine.UnplacedLesson;
import gr.skam.tutor.entity.BuildStamp;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Saving drafts on committed data, with engine results made by hand (no solver): what
 * happens when the data changed while the solver ran.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedDraftsTest {

    private static final BuildStamp STAMP = new BuildStamp(ServiceTestConfig.NOW, 0, 0);
    private static final String EMAIL = "committed-drafts@example.gr";
    private static final Score NO_COSTS = new Score(0, 0, 0, 0, 0);
    private static final Schedule EMPTY = new Schedule(List.of(), List.of(), NO_COSTS, true,
            List.of());

    private final TimetableDrafts drafts;
    private final TimetableService timetables;
    private final StudentFixtures fixtures;
    private final TeacherRepository teacherRecords;

    private Long teacherId;

    CommittedDraftsTest(TimetableDrafts drafts, TimetableService timetables,
            StudentFixtures fixtures, TeacherRepository teacherRecords) {
        this.drafts = drafts;
        this.timetables = timetables;
        this.fixtures = fixtures;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void createTeacher() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
    }

    @AfterEach
    void deleteTeacher() {
        teacherRecords.findByEmail(EMAIL).ifPresent(teacherRecords::delete);
    }

    private Timetable save(Schedule schedule) {
        return drafts.replaceDrafts(teacherId, List.of(schedule), STAMP).getFirst();
    }

    /**
     * A timetable naming a student deleted while the solver ran: the database refuses it, and
     * the rollback brings back the drafts the same transaction had already deleted.
     */
    @Test
    void aRefusedSaveLeavesTheEarlierDraftsAsTheyWere() {
        Timetable earlier = save(EMPTY);
        Schedule withADeletedStudent = new Schedule(List.of(),
                List.of(new UnplacedLesson(-1L, -1L, 1)), NO_COSTS, true, List.of());

        assertThatThrownBy(() -> save(withADeletedStudent))
                .isInstanceOf(DataIntegrityViolationException.class);

        timetables.activate(teacherId, earlier.id());
        assertThat(timetables.active(teacherId)).contains(earlier);
    }

    /** Two presses of the button, one after the other, as the teacher's lock orders them. */
    @Test
    void eachBuildGetsItsOwnDraftAndReplacesTheOnesBefore() {
        Timetable first = save(EMPTY);
        Timetable second = save(EMPTY);

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThatThrownBy(() -> timetables.activate(teacherId, first.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        timetables.activate(teacherId, second.id());
        assertThat(timetables.active(teacherId)).contains(second);
    }

    @Test
    void aTeacherDeletedWhileTheSolverRanIsNotFound() {
        assertThatThrownBy(() -> drafts.replaceDrafts(-1L, List.of(EMPTY), STAMP))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
