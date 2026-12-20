package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.LessonChange;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.engine.WeekMoment;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.service.ActiveTimetableFixtures.Active;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static gr.skam.tutor.service.ActiveTimetableFixtures.withMakeUp;
import static gr.skam.tutor.service.ActiveTimetableFixtures.withoutMakeUp;
import static gr.skam.tutor.service.SeenWeeks.timesOf;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Weeks rearranged from committed data, outside any test transaction: the package-private
 * reader needs its own, or the timetable's lazy lessons would fail to load. The clock stands
 * on Monday 7 September 2026, 11:00 in Athens.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedRearrangementTest {

    private static final String EMAIL = "committed-rearrangement@example.gr";
    private static final LocalDate THIS_WEEK = LocalDate.of(2026, 9, 7);
    private static final LocalTime FIVE = LocalTime.of(17, 0);
    private static final LocalTime SIX = LocalTime.of(18, 0);

    private final RearrangementService rearrangements;
    private final WatchingRearranger engine;
    private final ActiveTimetableFixtures timetables;
    private final AdjustmentFixtures adjustments;
    private final StudentService students;

    private Active active;

    CommittedRearrangementTest(RearrangementService rearrangements, WatchingRearranger engine,
            ActiveTimetableFixtures timetables, AdjustmentFixtures adjustments,
            StudentService students) {
        this.rearrangements = rearrangements;
        this.engine = engine;
        this.timetables = timetables;
        this.adjustments = adjustments;
        this.students = students;
    }

    @BeforeEach
    void activateATimetable() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        active = timetables.activate(EMAIL);
    }

    @AfterEach
    void deleteTeacher() {
        adjustments.deleteTeacher(EMAIL);
    }

    private RearrangedWeek rearrange(LocalDate weekStart, CancellationInput... cancellations) {
        return rearrangements.rearrange(active.teacherId(),
                new CancellationsInput(weekStart, List.of(cancellations)));
    }

    /** Άννα's only preference on another day is her third, Thursday 17:00. */
    @Test
    void aCancelledLessonIsMadeUpOnAnotherDayWithNamesAndItsOwnId() {
        TimetableLesson usual = active.lessonOfAnna();

        RearrangedWeek week = rearrange(THIS_WEEK, withMakeUp(usual));

        TimetableLesson madeUp = new TimetableLesson(usual.id(), DayOfWeek.THURSDAY, FIVE, SIX,
                "Αρχαία", "Άννα", "Γαλάτσι",
                List.of(new TimetableSeat(active.anna(), "Άννα", 3)));
        assertThat(week).isEqualTo(new RearrangedWeek(THIS_WEEK,
                timesOf(active.built().best().lessons()),
                List.of(active.lessonOfNikos(), madeUp, active.lessonOfEleni()),
                List.of(new LessonChange(usual, DayOfWeek.THURSDAY, FIVE, SIX)),
                List.of(), List.of(), true));
        assertThat(engine.sawTransaction()).isFalse();
    }

    @Test
    void twoLessonsMayGoWithoutAMakeUp() {
        RearrangedWeek week = rearrange(THIS_WEEK, withoutMakeUp(active.lessonOfAnna()),
                withoutMakeUp(active.lessonOfNikos()));

        assertThat(week).isEqualTo(new RearrangedWeek(THIS_WEEK,
                timesOf(active.built().best().lessons()),
                List.of(active.lessonOfEleni()), List.of(), List.of(), List.of(), true));
    }

    /** Thursday 17:00 is Άννα's only preference on another day, and it is forbidden to her. */
    @Test
    void aLessonThatFindsNoTimeIsListed() {
        adjustments.forbid(active.teacherId(), active.anna(), active.subjectId(),
                new WeeklyInterval(DayOfWeek.THURSDAY, FIVE, SIX));

        RearrangedWeek week = rearrange(THIS_WEEK, withMakeUp(active.lessonOfAnna()));

        assertThat(week.makeUps()).isEmpty();
        assertThat(week.noMakeUp()).containsExactly(active.lessonOfAnna());
    }

    /** Erasing Νίκος (GDPR) takes his lesson out of the active timetable; the rest still works. */
    @Test
    void aTimetableThatLostAnErasedStudentIsRearrangedWithTheRest() {
        students.delete(active.teacherId(), active.lessonOfNikos().students().getFirst()
                .studentId());

        RearrangedWeek week = rearrange(THIS_WEEK, withoutMakeUp(active.lessonOfAnna()));

        assertThat(week.lessons()).containsExactly(active.lessonOfEleni());
    }

    /** Μάνος prefers only Tuesday 16:00 and could come on Sunday 12:00, a spare hour: no rank. */
    @Test
    void aLessonIsMadeUpInTheSpareHoursTheStudentCanMake() {
        deleteTeacher();
        active = timetables.activateOneWithSpareHours(EMAIL);
        TimetableLesson usual = active.built().best().lessons().getFirst();

        RearrangedWeek week = rearrange(THIS_WEEK, withMakeUp(usual));

        assertThat(week.makeUps()).containsExactly(new LessonChange(usual, DayOfWeek.SUNDAY,
                LocalTime.NOON, LocalTime.of(13, 0)));
        assertThat(week.lessons().getFirst().students())
                .extracting(TimetableSeat::preferenceRank)
                .containsExactly(0);
    }

    @Test
    void theEngineGetsTheSpareHoursAndNowOnlyInTheCurrentWeek() {
        timetables.addSpareHoursOnSunday(active.teacherId());

        rearrange(THIS_WEEK, withMakeUp(active.lessonOfAnna()));

        assertThat(engine.lastChange().makeupHours().offered()).containsExactly(new WeekWindow(
                DayOfWeek.SUNDAY, LocalTime.of(11, 0), LocalTime.of(13, 0)));
        assertThat(engine.lastChange().now())
                .contains(new WeekMoment(DayOfWeek.MONDAY, LocalTime.of(11, 0)));

        rearrange(THIS_WEEK.plusWeeks(1), withMakeUp(active.lessonOfAnna()));

        assertThat(engine.lastChange().now()).isEmpty();
    }
}
