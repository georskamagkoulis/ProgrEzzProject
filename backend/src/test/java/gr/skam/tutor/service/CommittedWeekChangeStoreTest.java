package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.entity.WeekLessonChange;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.WeekChangedException;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import gr.skam.tutor.service.ActiveWeekReader.ActiveWeek;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;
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
 * What the store does when the week changed while the solver ran, with real commits: also
 * shows that its package-private method runs in a transaction, or the row lock would fail.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedWeekChangeStoreTest {

    private static final String EMAIL = "committed-week-store@example.gr";
    private static final LocalDate THIS_WEEK = LocalDate.of(2026, 9, 7);

    private final WeekChangeStore store;
    private final ActiveWeekReader reader;
    private final StudentService students;
    private final ActiveTimetableFixtures timetables;
    private final AdjustmentFixtures adjustments;

    private Active active;
    private ActiveWeek before;

    CommittedWeekChangeStoreTest(WeekChangeStore store, ActiveWeekReader reader,
            StudentService students, ActiveTimetableFixtures timetables,
            AdjustmentFixtures adjustments) {
        this.store = store;
        this.reader = reader;
        this.students = students;
        this.timetables = timetables;
        this.adjustments = adjustments;
    }

    @BeforeEach
    void readAWeek() {
        deleteTeacher();
        active = timetables.activate(EMAIL);
        before = reader.read(active.teacherId(), THIS_WEEK);
    }

    @AfterEach
    void deleteTeacher() {
        adjustments.deleteTeacher(EMAIL);
    }

    private void saveWithout(Long lessonId) {
        store.replace(active.teacherId(), THIS_WEEK, before,
                List.of(new WeekLessonChange(lessonId, THIS_WEEK, 1, null)));
    }

    private List<Long> notHeld() {
        return reader.read(active.teacherId(), THIS_WEEK).week().stream()
                .filter(lesson -> lesson.thisWeek().isEmpty())
                .map(WeekLesson::id)
                .toList();
    }

    /** Two confirmations at once read the same week; the later to save finds it changed. */
    @Test
    void theSecondOfTwoConfirmationsAtOnceIsRefused() {
        saveWithout(active.lessonOfAnna().id());

        assertThatThrownBy(() -> saveWithout(active.lessonOfNikos().id()))
                .isInstanceOf(WeekChangedException.class);

        assertThat(notHeld()).containsExactly(active.lessonOfAnna().id());
    }

    /** Otherwise a lesson could be saved at a time forbidden just before. */
    @Test
    void aTimeForbiddenMeanwhileRefusesTheWeek() {
        adjustments.forbid(active.teacherId(), active.anna(), active.subjectId(),
                new WeeklyInterval(DayOfWeek.THURSDAY, LocalTime.of(17, 0), LocalTime.of(18, 0)));

        assertThatThrownBy(() -> saveWithout(active.lessonOfAnna().id()))
                .isInstanceOf(WeekChangedException.class);

        assertThat(notHeld()).isEmpty();
    }

    @Test
    void hoursChangedMeanwhileRefuseTheWeek() {
        timetables.stopTuesdays(active.teacherId());

        assertThatThrownBy(() -> saveWithout(active.lessonOfAnna().id()))
                .isInstanceOf(WeekChangedException.class);

        assertThat(notHeld()).isEmpty();
    }

    @Test
    void aStudentErasedMeanwhileRefusesTheWeek() {
        students.delete(active.teacherId(), active.anna());

        assertThatThrownBy(() -> saveWithout(active.lessonOfNikos().id()))
                .isInstanceOf(WeekChangedException.class);

        assertThat(notHeld()).isEmpty();
    }

    /** Erasing Άννα (GDPR) takes the change of her lesson too, and its cancellation. */
    @Test
    void theChangesOfAnErasedStudentGoWithThem() {
        saveWithout(active.lessonOfAnna().id());

        students.delete(active.teacherId(), active.anna());

        List<WeekLesson> after = reader.read(active.teacherId(), THIS_WEEK).week();
        assertThat(after).extracting(WeekLesson::id).containsExactly(
                active.lessonOfNikos().id(), active.lessonOfEleni().id());
        assertThat(after).extracting(WeekLesson::cancellations).containsOnly(0);
    }
}
