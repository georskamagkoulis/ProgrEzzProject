package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.exception.TimetablesChangedException;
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
 * Locked lessons and forbidden times stored in the database, through the button, on committed
 * data, with the three students of {@link FourChoiceStudents}: Άννα first wants Tuesday 16:00,
 * then Tuesday 19:00, then Thursday 17:00.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedAdjustmentsTest {

    private static final String EMAIL = "committed-adjustments@example.gr";
    private static final WeeklyInterval PAIR_TIME = new WeeklyInterval(DayOfWeek.TUESDAY,
            LocalTime.of(16, 0), LocalTime.of(17, 30));

    private final ScheduleService schedules;
    private final TimetableDrafts drafts;
    private final StudentFixtures fixtures;
    private final StudentService students;
    private final AdjustmentFixtures adjustments;

    private Long teacherId;
    private Long subjectId;
    private Long anna;
    private Long galatsi;

    CommittedAdjustmentsTest(ScheduleService schedules, TimetableDrafts drafts,
            StudentFixtures fixtures, StudentService students, AdjustmentFixtures adjustments) {
        this.schedules = schedules;
        this.drafts = drafts;
        this.fixtures = fixtures;
        this.students = students;
        this.adjustments = adjustments;
    }

    @BeforeEach
    void registerThreeStudents() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeacher();
        teacherId = fixtures.teacher(EMAIL);
        fixtures.standardSetup(teacherId);
        subjectId = fixtures.subject(teacherId, "Αρχαία");
        galatsi = fixtures.regionId("Γαλάτσι");
        anna = FourChoiceStudents.register(students, teacherId, subjectId, galatsi).getFirst();
    }

    @AfterEach
    void deleteTeacher() {
        adjustments.deleteTeacher(EMAIL);
    }

    private static WeeklyInterval hour(DayOfWeek day, int startHour) {
        return new WeeklyInterval(day, LocalTime.of(startHour, 0),
                LocalTime.of(startHour + 1, 0));
    }

    private void forbidAnna(WeeklyInterval time) {
        adjustments.forbid(teacherId, anna, subjectId, time);
    }

    private void lockAnnaAlone(WeeklyInterval time) {
        adjustments.lockAlone(teacherId, subjectId, time, new LessonHome(anna, galatsi));
    }

    private TimetableLesson lessonOfAnna(Timetable timetable) {
        return timetable.lessons().stream()
                .filter(lesson -> lesson.students().stream()
                        .map(TimetableSeat::studentId)
                        .anyMatch(anna::equals))
                .findFirst()
                .orElseThrow();
    }

    /**
     * Two more students who both want Tuesday 16:00-18:00, locked as a pair (90 minutes) at
     * the home of the second, listed second first.
     *
     * @return the ids of the two, in the order they registered
     */
    private List<Long> lockAPairAtTheHomeOfTheSecond() {
        Long first = fixtures.studentTaking(teacherId, subjectId, "pair-first@example.gr");
        Long second = fixtures.studentTaking(teacherId, subjectId, "pair-second@example.gr");
        adjustments.lock(teacherId, subjectId, PAIR_TIME, new LessonHome(second, galatsi),
                List.of(second, first));
        return List.of(first, second);
    }

    @Test
    void aStoredGroupLockKeepsItsStudentsAndItsHost() {
        List<Long> pair = lockAPairAtTheHomeOfTheSecond();

        TimetableLesson lesson = schedules.generate(teacherId).best().lessons().stream()
                .filter(found -> found.start().equals(PAIR_TIME.start()))
                .findFirst()
                .orElseThrow();

        assertThat(lesson.students()).extracting(TimetableSeat::studentId)
                .containsExactlyElementsOf(pair);
        assertThat(lesson.host()).isEqualTo("Μαθητής pair-second@example.gr");
    }

    /**
     * Erasing a member who is not the host deletes the whole lock: one student less is a
     * lesson of another length, which would fit nowhere and stop the button.
     */
    @Test
    void erasingAMemberOfALockedGroupDeletesTheWholeLock() {
        Long first = lockAPairAtTheHomeOfTheSecond().getFirst();
        int before = adjustments.versionOf(teacherId);

        students.delete(teacherId, first);

        assertThat(adjustments.locksOf(teacherId)).isEmpty();
        assertThat(adjustments.versionOf(teacherId)).isEqualTo(before + 1);
        assertThat(schedules.generate(teacherId).best().lessons()).isNotEmpty();
    }

    /** Erasing the host deletes the lock too, through the service first, then the database. */
    @Test
    void erasingTheHostOfALockedGroupDeletesTheLockAndCountsAChange() {
        Long second = lockAPairAtTheHomeOfTheSecond().getLast();
        int before = adjustments.versionOf(teacherId);

        students.delete(teacherId, second);

        assertThat(adjustments.locksOf(teacherId)).isEmpty();
        assertThat(adjustments.versionOf(teacherId)).isEqualTo(before + 1);
    }

    /** Both are in the one lock, which is deleted, and counted, once. */
    @Test
    void erasingAWholeLockedGroupTogetherCountsOneChange() {
        List<Long> pair = lockAPairAtTheHomeOfTheSecond();
        int before = adjustments.versionOf(teacherId);

        students.deleteAll(teacherId, pair);

        assertThat(adjustments.locksOf(teacherId)).isEmpty();
        assertThat(adjustments.versionOf(teacherId)).isEqualTo(before + 1);
        assertThat(students.list(teacherId)).extracting(StudentSummary::id)
                .doesNotContainAnyElementsOf(pair);
    }

    @Test
    void erasingAStudentWithoutLocksChangesNoAdjustments() {
        lockAnnaAlone(hour(DayOfWeek.THURSDAY, 17));
        Long other = fixtures.studentTaking(teacherId, subjectId, "unlocked@example.gr");

        students.delete(teacherId, other);

        assertThat(adjustments.locksOf(teacherId)).hasSize(1);
        assertThat(adjustments.versionOf(teacherId)).isZero();
    }

    /** After a build with the new adjustments, one more is solved and saved again. */
    @Test
    void oneMoreAfterBuildingWithTheNewAdjustmentsIsAllowed() {
        schedules.generate(teacherId);
        adjustments.changeAdjustments(teacherId);
        schedules.generate(teacherId);

        assertThat(schedules.another(teacherId)).isPresent();
    }

    @Test
    void aStoredForbiddenTimeSendsTheStudentToTheNextChoice() {
        forbidAnna(hour(DayOfWeek.TUESDAY, 16));

        TimetableLesson lesson = lessonOfAnna(schedules.generate(teacherId).best());

        assertThat(lesson.day()).isEqualTo(DayOfWeek.TUESDAY);
        assertThat(lesson.start()).isEqualTo(LocalTime.of(19, 0));
    }

    /** Thursday 17:00 is only her third choice, but it is locked. */
    @Test
    void aStoredLockKeepsTheLesson() {
        lockAnnaAlone(hour(DayOfWeek.THURSDAY, 17));

        TimetableLesson lesson = lessonOfAnna(schedules.generate(teacherId).best());

        assertThat(lesson.day()).isEqualTo(DayOfWeek.THURSDAY);
        assertThat(lesson.start()).isEqualTo(LocalTime.of(17, 0));
    }

    @Test
    void aBuildKeepsTheAdjustmentsVersionItWasMadeWith() {
        schedules.generate(teacherId);
        assertThat(drafts.latestBuild(teacherId).adjustmentsVersion()).isZero();

        adjustments.changeAdjustments(teacherId);
        schedules.generate(teacherId);

        assertThat(drafts.latestBuild(teacherId).adjustmentsVersion()).isEqualTo(1);
    }

    /** One more would be compared with timetables built under other rules. */
    @Test
    void oneMoreAfterTheAdjustmentsChangedIsRefused() {
        schedules.generate(teacherId);
        adjustments.changeAdjustments(teacherId);

        assertThatThrownBy(() -> schedules.another(teacherId))
                .isInstanceOf(TimetablesChangedException.class);
    }

    /** The adjustments changed while the engine solved one more: nothing is saved. */
    @Test
    void anAlternativeSolvedBeforeTheAdjustmentsChangedIsNotSaved() {
        schedules.generate(teacherId);
        TimetableDrafts.Build read = drafts.latestBuild(teacherId);
        adjustments.changeAdjustments(teacherId);

        assertThatThrownBy(() -> drafts.addAlternative(teacherId, read,
                read.schedules().getLast()))
                .isInstanceOf(TimetablesChangedException.class);
        assertThat(drafts.latestBuild(teacherId).ids()).isEqualTo(read.ids());
    }

    /** GDPR erasure: nothing of the student stays in the adjustments. */
    @Test
    void erasingAStudentDeletesTheirForbiddenTimesAndTheLocksAtTheirHome() {
        forbidAnna(hour(DayOfWeek.TUESDAY, 16));
        lockAnnaAlone(hour(DayOfWeek.THURSDAY, 17));

        students.delete(teacherId, anna);

        assertThat(adjustments.forbiddenOf(teacherId)).isEmpty();
        assertThat(adjustments.locksOf(teacherId)).isEmpty();
    }
}
