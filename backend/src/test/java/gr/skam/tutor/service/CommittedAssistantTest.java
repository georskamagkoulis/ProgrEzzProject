package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.AdjustmentList;
import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.ForbiddenTimeView;
import gr.skam.tutor.dto.LockedLessonView;
import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.SetAsideReason;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.exception.ResourceNotFoundException;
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
import static org.assertj.core.api.Assertions.tuple;

/**
 * The assistant on committed data, with the three students of {@link FourChoiceStudents}:
 * the first build puts Άννα on Tuesday 16:00 and Νίκος on Tuesday 17:00, both alone.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedAssistantTest {

    private static final String EMAIL = "committed-assistant@example.gr";
    private static final String OTHER_EMAIL = "committed-assistant-other@example.gr";
    private static final LocalTime FOUR = LocalTime.of(16, 0);
    private static final LocalTime FIVE = LocalTime.of(17, 0);

    private final AssistantService assistant;
    private final ScheduleService schedules;
    private final StudentFixtures fixtures;
    private final StudentService students;
    private final AdjustmentFixtures adjustments;

    private Long teacherId;
    private Long anna;
    private Long nikos;

    CommittedAssistantTest(AssistantService assistant, ScheduleService schedules,
            StudentFixtures fixtures, StudentService students, AdjustmentFixtures adjustments) {
        this.assistant = assistant;
        this.schedules = schedules;
        this.fixtures = fixtures;
        this.students = students;
        this.adjustments = adjustments;
    }

    @BeforeEach
    void registerThreeStudents() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        teacherId = fixtures.teacher(EMAIL);
        fixtures.standardSetup(teacherId);
        Long subjectId = fixtures.subject(teacherId, "Αρχαία");
        List<Long> three = FourChoiceStudents.register(students, teacherId, subjectId,
                fixtures.regionId("Γαλάτσι"));
        anna = three.get(0);
        nikos = three.get(1);
    }

    @AfterEach
    void deleteTeachers() {
        adjustments.deleteTeacher(EMAIL);
        adjustments.deleteTeacher(OTHER_EMAIL);
    }

    private static Long lessonOf(Timetable timetable, Long studentId) {
        return timetable.lessons().stream()
                .filter(lesson -> lesson.students().stream()
                        .map(TimetableSeat::studentId)
                        .anyMatch(studentId::equals))
                .map(TimetableLesson::id)
                .findFirst()
                .orElseThrow();
    }

    private Long buildAndFindTheLessonOfAnna() {
        return lessonOf(schedules.generate(teacherId).best(), anna);
    }

    private int version() {
        return adjustments.versionOf(teacherId);
    }

    @Test
    void aLockedLessonIsListedWithNamesAndLockingItAgainChangesNothing() {
        Long lesson = buildAndFindTheLessonOfAnna();

        Long lock = assistant.lock(teacherId, lesson);

        assertThat(assistant.lock(teacherId, lesson)).isEqualTo(lock);
        assertThat(assistant.list(teacherId)).isEqualTo(new AdjustmentList(
                List.of(new LockedLessonView(lock, DayOfWeek.TUESDAY, FOUR, FIVE, "Αρχαία",
                        "Άννα", "Γαλάτσι", List.of("Άννα"))),
                List.of()));
        assertThat(version()).isEqualTo(1);
    }

    @Test
    void forbiddingALockedLessonUnlocksItAndTheNextBuildMovesTheStudent() {
        Long lesson = buildAndFindTheLessonOfAnna();
        assistant.lock(teacherId, lesson);

        assistant.forbid(teacherId, lesson);

        AdjustmentList list = assistant.list(teacherId);
        assertThat(list.locks()).isEmpty();
        assertThat(list.forbidden()).extracting(ForbiddenTimeView::student,
                ForbiddenTimeView::subject, ForbiddenTimeView::day, ForbiddenTimeView::start)
                .containsExactly(tuple("Άννα", "Αρχαία",
                        DayOfWeek.TUESDAY, FOUR));
        assertThat(version()).isEqualTo(2);
        TimetableLesson moved = schedules.generate(teacherId).best().lessons().stream()
                .filter(found -> found.students().getFirst().studentId().equals(anna))
                .findFirst()
                .orElseThrow();
        assertThat(moved.start()).isEqualTo(LocalTime.of(19, 0));
    }

    /**
     * Άννα's lesson locked from the best timetable (Tuesday 16:00), then from the first
     * alternative (Tuesday 19:00): one lesson a day of a subject, so the newer lock wins. The
     * older one is set aside with its names, and stays stored.
     */
    @Test
    void ofTwoLocksOfAStudentTheNewestIsKeptAndTheOlderSetAsideButStored() {
        TimetableChoices first = schedules.generate(teacherId);
        assertThat(first.setAsideLocks()).isEmpty();
        Long older = assistant.lock(teacherId, lessonOf(first.best(), anna));
        Long newer = assistant.lock(teacherId,
                lessonOf(first.alternatives().getFirst().timetable(), anna));

        TimetableChoices rebuilt = schedules.generate(teacherId);

        assertThat(rebuilt.setAsideLocks()).containsExactly(new SetAsideLock(
                new LockedLessonView(older, DayOfWeek.TUESDAY, FOUR, FIVE, "Αρχαία", "Άννα",
                        "Γαλάτσι", List.of("Άννα")),
                SetAsideReason.SAME_SUBJECT_SAME_DAY, List.of(newer)));
        assertThat(rebuilt.best().lessons())
                .filteredOn(lesson -> lesson.students().getFirst().studentId().equals(anna))
                .extracting(TimetableLesson::start)
                .containsExactly(LocalTime.of(19, 0));
        assertThat(assistant.list(teacherId).locks())
                .extracting(LockedLessonView::id)
                .containsExactly(older, newer);
    }

    /**
     * Built with Άννα's hour locked on Tuesday 16:00; then a lesson alone lasts 30 minutes.
     * The hour lock no longer fits, so an alternative would set it aside, though the build
     * said its timetables keep it: "one more" asks for a new build, which lists the lock set
     * aside.
     */
    @Test
    void oneMoreIsRefusedWhenALockOfTheBuildNoLongerFits() {
        Long lock = assistant.lock(teacherId, buildAndFindTheLessonOfAnna());
        assertThat(schedules.generate(teacherId).setAsideLocks()).isEmpty();

        adjustments.shortenLessonsAlone(teacherId);

        assertThatThrownBy(() -> schedules.another(teacherId))
                .isInstanceOf(TimetablesChangedException.class)
                .hasMessageContaining("no longer fits");
        assertThat(schedules.generate(teacherId).setAsideLocks())
                .extracting(found -> found.lock().id(), SetAsideLock::reason)
                .containsExactly(tuple(lock, SetAsideReason.NO_LONGER_FITS));
    }

    @Test
    void lockingAForbiddenLessonAllowsItsTimeAgain() {
        Long lesson = buildAndFindTheLessonOfAnna();
        assistant.forbid(teacherId, lesson);

        assistant.lock(teacherId, lesson);

        AdjustmentList list = assistant.list(teacherId);
        assertThat(list.forbidden()).isEmpty();
        assertThat(list.locks()).hasSize(1);
        assertThat(version()).isEqualTo(2);
    }

    @Test
    void forbiddingTheSameLessonTwiceForbidsItOnce() {
        Long lesson = buildAndFindTheLessonOfAnna();

        assistant.forbid(teacherId, lesson);
        assistant.forbid(teacherId, lesson);

        assertThat(assistant.list(teacherId).forbidden()).hasSize(1);
        assertThat(version()).isEqualTo(1);
    }

    @Test
    void unlockAndAllowRemoveOneEachAndCountAChangeEach() {
        Timetable built = schedules.generate(teacherId).best();
        Long lock = assistant.lock(teacherId, lessonOf(built, anna));
        assistant.forbid(teacherId, lessonOf(built, nikos));
        Long forbidden = assistant.list(teacherId).forbidden().getFirst().id();

        assistant.unlock(teacherId, lock);
        assistant.allow(teacherId, forbidden);

        assertThat(assistant.list(teacherId)).isEqualTo(new AdjustmentList(List.of(),
                List.of()));
        assertThat(version()).isEqualTo(4);
    }

    @Test
    void clearRemovesEverythingAsOneChangeAndNothingIsNoChange() {
        Timetable built = schedules.generate(teacherId).best();
        assistant.lock(teacherId, lessonOf(built, anna));
        assistant.forbid(teacherId, lessonOf(built, nikos));

        assistant.clear(teacherId);
        assistant.clear(teacherId);

        assertThat(adjustments.locksOf(teacherId)).isEmpty();
        assertThat(adjustments.forbiddenOf(teacherId)).isEmpty();
        assertThat(version()).isEqualTo(3);
    }

    /** A teacher can never reach another teacher's lessons, locks or forbidden times. */
    @Test
    void anotherTeachersLessonsAndAdjustmentsAreNotFound() {
        Timetable built = schedules.generate(teacherId).best();
        Long lock = assistant.lock(teacherId, lessonOf(built, anna));
        assistant.forbid(teacherId, lessonOf(built, nikos));
        Long forbidden = assistant.list(teacherId).forbidden().getFirst().id();
        Long other = theOtherTeacherWithALock();
        Long lessonOfAnna = lessonOf(built, anna);

        assertThatThrownBy(() -> assistant.lock(other, lessonOfAnna))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> assistant.forbid(other, lessonOfAnna))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> assistant.unlock(other, lock))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> assistant.allow(other, forbidden))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> students.delete(other, anna))
                .isInstanceOf(ResourceNotFoundException.class);
        assistant.clear(other);

        assertThat(assistant.list(other)).isEqualTo(new AdjustmentList(List.of(), List.of()));
        assertThat(adjustments.versionOf(other)).isEqualTo(2);
        assertThat(assistant.list(teacherId).locks()).hasSize(1);
        assertThat(assistant.list(teacherId).forbidden()).hasSize(1);
        assertThat(version()).isEqualTo(2);
    }

    /** A second teacher with a timetable of their own and one locked lesson in it. */
    private Long theOtherTeacherWithALock() {
        Long other = fixtures.teacher(OTHER_EMAIL);
        Long theirSubject = fixtures.subject(other, "Αρχαία");
        Long theirStudent = fixtures.studentTaking(other, theirSubject, "theirs@example.gr");
        assistant.lock(other, lessonOf(schedules.generate(other).best(), theirStudent));
        return other;
    }

    @Test
    void anUnknownLessonOrTeacherIsNotFound() {
        assertThatThrownBy(() -> assistant.lock(teacherId, Long.MAX_VALUE))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> assistant.clear(Long.MAX_VALUE))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(version()).isZero();
    }

    /**
     * Two students who want a group in Λατινικά on Thursday 17:00-19:00 share a lesson.
     * Once the one who is not the host is erased, the saved lesson is no longer the one built.
     */
    @Test
    void aLessonThatLostAStudentCannotBeLocked() {
        Long latin = fixtures.subject(teacherId, "Λατινικά");
        students.register(teacherId, wantsAGroup("Σοφία", "sofia", latin));
        students.register(teacherId, wantsAGroup("Πέτρος", "petros", latin));
        TimetableLesson pair = schedules.generate(teacherId).best().lessons().stream()
                .filter(lesson -> lesson.students().size() == 2)
                .findFirst()
                .orElseThrow();
        Long member = pair.students().stream()
                .filter(seat -> !seat.fullName().equals(pair.host()))
                .map(TimetableSeat::studentId)
                .findFirst()
                .orElseThrow();
        students.delete(teacherId, member);

        assertThatThrownBy(() -> assistant.lock(teacherId, pair.id()))
                .isInstanceOf(TimetablesChangedException.class);
        assertThat(adjustments.locksOf(teacherId)).isEmpty();
    }

    private StudentInput wantsAGroup(String name, String emailName, Long latin) {
        return new StudentInput(name, emailName + "@example.gr", Grade.LYK_B,
                fixtures.regionId("Γαλάτσι"),
                List.of(new EnrollmentInput(latin, 1, GroupPreference.GROUP)),
                List.of(StudentFixtures.window(DayOfWeek.THURSDAY, "17:00", "19:00")), List.of());
    }
}
