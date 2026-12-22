package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;

import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.entity.ActiveTimetable;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.exception.RebuildNeededException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Saved drafts and the active timetable. Every read after a write first flushes and clears
 * the persistence context, so it comes from the database, not from Hibernate's cache.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class TimetableServiceTest {

    private final TimetableService timetables;
    private final ScheduleService schedules;
    private final StudentFixtures fixtures;
    private final LessonSetupService lessons;
    private final TestEntityManager entityManager;

    private Long teacherId;
    private Long otherSubjectId;

    TimetableServiceTest(TimetableService timetables, ScheduleService schedules,
            StudentFixtures fixtures, LessonSetupService lessons,
            TestEntityManager entityManager) {
        this.timetables = timetables;
        this.schedules = schedules;
        this.fixtures = fixtures;
        this.lessons = lessons;
        this.entityManager = entityManager;
    }

    @BeforeEach
    void setUpTeacher() {
        teacherId = fixtures.teacher("maria@example.gr");
        Long subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        // A second subject: students of different subjects never share a lesson.
        otherSubjectId = lessons.addSubject(teacherId, new SubjectInput("Λατινικά"));
        fixtures.studentTaking(teacherId, subjectId, "anna@example.gr");
    }

    private Timetable build() {
        Timetable built = schedules.generate(teacherId).best();
        fromTheDatabase();
        return built;
    }

    private void fromTheDatabase() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void aBuiltTimetableIsSavedAndReadBackTheSameWhenActive() {
        Timetable built = build();

        timetables.activate(teacherId, built.id());
        fromTheDatabase();

        assertThat(built.lessons()).isNotEmpty();
        assertThat(built.needsRebuild()).isFalse();
        assertThat(timetables.active(teacherId)).contains(built);
    }

    @Test
    void noTimetableIsActiveUntilTheTeacherChoosesOne() {
        build();

        assertThat(timetables.active(teacherId)).isEmpty();
        assertThat(timetables.active(-1L)).isEmpty();
    }

    @Test
    void aNewBuildReplacesTheDraftsButNeverTheActiveTimetable() {
        Timetable chosen = build();
        timetables.activate(teacherId, chosen.id());
        Timetable replaced = build();
        Timetable latest = build();

        assertThatThrownBy(() -> timetables.activate(teacherId, replaced.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(timetables.active(teacherId)).contains(chosen);

        timetables.activate(teacherId, latest.id());
        fromTheDatabase();
        assertThat(timetables.active(teacherId)).contains(latest);
        // The earlier choice is a draft now: the next build deletes it.
        build();
        assertThatThrownBy(() -> timetables.activate(teacherId, chosen.id()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void choosingTheActiveTimetableAgainChangesNothing() {
        Timetable built = build();
        timetables.activate(teacherId, built.id());

        timetables.activate(teacherId, built.id());
        fromTheDatabase();

        assertThat(timetables.active(teacherId)).contains(built);
    }

    @Test
    void anotherTeachersTimetableCannotBeChosen() {
        Timetable mine = build();
        timetables.activate(teacherId, mine.id());
        Long otherTeacher = fixtures.teacher("nikos@example.gr");

        assertThatThrownBy(() -> timetables.activate(otherTeacher, mine.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(timetables.active(otherTeacher)).isEmpty();
        assertThat(timetables.active(teacherId)).contains(mine);
    }

    /** The service checks it first; the database's own foreign key is the second guard. */
    @Test
    void theDatabaseRefusesAnActiveTimetableOfAnotherTeacher() {
        Timetable mine = build();
        Long otherTeacher = fixtures.teacher("nikos@example.gr");

        entityManager.persist(new ActiveTimetable(otherTeacher, mine.id()));

        assertThatThrownBy(entityManager::flush).isInstanceOf(PersistenceException.class);
    }

    /** GDPR erasure: the database deletes the student's lessons from saved timetables too. */
    @Test
    void erasingAStudentRemovesTheirLessonsFromTheActiveTimetable() {
        Long eleni = fixtures.studentTaking(teacherId, otherSubjectId, "eleni@example.gr");
        Timetable built = build();
        timetables.activate(teacherId, built.id());

        // As StudentService.delete does it.
        entityManager.remove(entityManager.find(Student.class, eleni));
        fromTheDatabase();

        assertThat(timetables.active(teacherId).orElseThrow().lessons())
                .flatExtracting(TimetableLesson::students)
                .extracting(TimetableSeat::studentId)
                .isNotEmpty()
                .doesNotContain(eleni);
        assertThat(timetables.active(teacherId).orElseThrow().needsRebuild()).isTrue();
    }

    /** Stage 5 decision 2: a timetable that needs rebuilding is chosen only once accepted. */
    @Test
    void aTimetableThatNeedsRebuildingIsChosenOnlyOnceAccepted() {
        Long eleni = fixtures.studentTaking(teacherId, otherSubjectId, "eleni@example.gr");
        Timetable built = build();
        entityManager.remove(entityManager.find(Student.class, eleni));
        fromTheDatabase();

        assertThatThrownBy(() -> timetables.activate(teacherId, built.id()))
                .isInstanceOf(RebuildNeededException.class);
        assertThat(timetables.active(teacherId)).isEmpty();

        timetables.activate(teacherId, built.id(), true);
        // Already the active one: nothing changes, so nothing to accept.
        timetables.activate(teacherId, built.id());
        assertThat(timetables.active(teacherId)).map(Timetable::id).contains(built.id());
    }

    /** Deleting a subject takes its lessons out of saved timetables, through the database. */
    @Test
    void deletingASubjectRemovesItsLessonsAndAsksForARebuild() {
        fixtures.studentTaking(teacherId, otherSubjectId, "eleni@example.gr");
        Timetable built = build();
        timetables.activate(teacherId, built.id());

        // The student drops the subject first: a subject with students cannot be deleted.
        entityManager.getEntityManager()
                .createNativeQuery("delete from enrollment where subject_id = :subjectId")
                .setParameter("subjectId", otherSubjectId)
                .executeUpdate();
        lessons.deleteSubject(teacherId, otherSubjectId);
        fromTheDatabase();

        Timetable active = timetables.active(teacherId).orElseThrow();
        assertThat(active.lessons()).extracting(TimetableLesson::subject)
                .containsExactly("Αρχαία");
        assertThat(active.needsRebuild()).isTrue();
    }

    @Test
    void lessonsKeepTheEngineWeekOrder() {
        // Two subjects in Tuesday 16:00-18:00: one lesson at 16:00, the other at 17:00.
        fixtures.studentTaking(teacherId, otherSubjectId, "petros@example.gr");
        Timetable built = build();
        timetables.activate(teacherId, built.id());
        fromTheDatabase();

        assertThat(timetables.active(teacherId).orElseThrow().lessons())
                .extracting(TimetableLesson::day, TimetableLesson::start)
                .containsExactly(tuple(DayOfWeek.TUESDAY, LocalTime.of(16, 0)),
                        tuple(DayOfWeek.TUESDAY, LocalTime.of(17, 0)));
    }

    @Test
    void nullArgumentsAreProgrammingErrors() {
        assertThatThrownBy(() -> timetables.activate(null, 1L))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> timetables.activate(teacherId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> timetables.active(null))
                .isInstanceOf(NullPointerException.class);
    }
}
