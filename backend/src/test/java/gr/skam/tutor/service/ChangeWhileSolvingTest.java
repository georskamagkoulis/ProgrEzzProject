package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.FormAnswer;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.Score;
import gr.skam.tutor.entity.BuildStamp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** A student who changes their answer after the engine's data was read, before it is saved. */
@DataJpaTest
@Import(ServiceTestConfig.class)
class ChangeWhileSolvingTest {

    private static final Schedule EMPTY = new Schedule(List.of(), List.of(),
            new Score(0, 0, 0, 0, 0), true, List.of());

    private final ActiveTimetableFixtures fixtures;
    private final TimetableDrafts drafts;
    private final TimetableService timetables;
    private final StudentService students;
    private final StudentFormService forms;

    private Long teacherId;
    private Long studentId;

    ChangeWhileSolvingTest(ActiveTimetableFixtures fixtures, TimetableDrafts drafts,
            TimetableService timetables, StudentService students, StudentFormService forms) {
        this.fixtures = fixtures;
        this.drafts = drafts;
        this.timetables = timetables;
        this.students = students;
        this.forms = forms;
    }

    @BeforeEach
    void activateATimetable() {
        ActiveTimetableFixtures.Active active = fixtures.activate("while-solving@example.gr");
        teacherId = active.teacherId();
        studentId = active.anna();
    }

    private void renameAnna() {
        String link = forms.renewAnswerLink(teacherId, studentId).token();
        StudentInput old = forms.answer(link).student();
        forms.change(link, new FormAnswer(new StudentInput("Άννα Μαρία", old.email(),
                old.grade(), old.regionId(), old.enrollments(), old.preferences(),
                old.makeup()), true));
    }

    private void useATimetableReadAt(BuildStamp read) {
        timetables.activate(teacherId,
                drafts.replaceDrafts(teacherId, List.of(EMPTY), read).getFirst().id());
    }

    /** The clock of these tests stands still: only the version can tell which came first. */
    @Test
    void theNewTimetableDoesNotKnowTheChange() {
        BuildStamp read = drafts.latestBuild(teacherId).next();
        renameAnna();
        useATimetableReadAt(read);

        assertThat(students.list(teacherId)).filteredOn(StudentSummary::changedSinceTimetable)
                .extracting(StudentSummary::id).containsExactly(studentId);
    }

    @Test
    void aTimetableReadAfterTheChangeKnowsIt() {
        renameAnna();
        useATimetableReadAt(drafts.latestBuild(teacherId).next());

        assertThat(students.list(teacherId))
                .noneMatch(StudentSummary::changedSinceTimetable);
    }
}
