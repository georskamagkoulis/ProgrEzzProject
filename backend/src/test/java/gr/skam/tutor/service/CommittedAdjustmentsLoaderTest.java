package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.engine.Adjustments;
import gr.skam.tutor.engine.ForbiddenTime;
import gr.skam.tutor.engine.LessonLock;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.WeeklyInterval;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link AdjustmentsLoader#load} and {@link StudentErasure#erase} called outside any
 * transaction, on committed data: the loader reads a lazy collection, so it fails unless its own
 * transaction applies, and the erasure must refuse to run alone.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedAdjustmentsLoaderTest {

    private static final String EMAIL = "committed-loader@example.gr";
    private static final String OTHER_EMAIL = "committed-loader-other@example.gr";
    private static final WeeklyInterval PAIR_TIME = new WeeklyInterval(DayOfWeek.TUESDAY,
            LocalTime.of(16, 0), LocalTime.of(17, 30));

    private final AdjustmentsLoader loader;
    private final StudentFixtures fixtures;
    private final AdjustmentFixtures adjustments;
    private final StudentErasure erasure;

    private Long teacherId;
    private Long subjectId;
    private Long galatsi;

    CommittedAdjustmentsLoaderTest(AdjustmentsLoader loader, StudentFixtures fixtures,
            AdjustmentFixtures adjustments, StudentErasure erasure) {
        this.loader = loader;
        this.erasure = erasure;
        this.fixtures = fixtures;
        this.adjustments = adjustments;
    }

    @BeforeEach
    void registerTeacher() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        teacherId = fixtures.teacher(EMAIL);
        subjectId = fixtures.subject(teacherId, "Αρχαία");
        galatsi = fixtures.regionId("Γαλάτσι");
    }

    @AfterEach
    void deleteTeachers() {
        adjustments.deleteTeacher(EMAIL);
        adjustments.deleteTeacher(OTHER_EMAIL);
    }

    /** Stored second student first; read in ascending id order, with the host as locked. */
    @Test
    void aGroupLockIsReadWithItsStudentsInIdOrderAndItsHost() {
        Long first = fixtures.studentTaking(teacherId, subjectId, "first@example.gr");
        Long second = fixtures.studentTaking(teacherId, subjectId, "second@example.gr");
        adjustments.lock(teacherId, subjectId, PAIR_TIME, new LessonHome(second, galatsi),
                List.of(second, first));
        adjustments.forbid(teacherId, first, subjectId, PAIR_TIME);

        Adjustments read = loader.load(teacherId);

        WeekWindow time = new WeekWindow(DayOfWeek.TUESDAY, LocalTime.of(16, 0),
                LocalTime.of(17, 30));
        assertThat(read.locked())
                .extracting(LessonLock::lesson)
                .containsExactly(new PlacedLesson(subjectId, time, second, galatsi,
                        List.of(new Seat(first, 1), new Seat(second, 1))));
        assertThat(read.forbidden()).containsExactly(new ForbiddenTime(first, subjectId, time));
    }

    /** The row lock and the deletions only mean something committed together. */
    @Test
    void erasureRefusesToRunOutsideATransaction() {
        Long student = fixtures.studentTaking(teacherId, subjectId, "kept@example.gr");

        assertThatThrownBy(() -> erasure.erase(teacherId, student))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void anotherTeachersAdjustmentsStayOut() {
        Long otherTeacher = fixtures.teacher(OTHER_EMAIL);
        Long otherSubject = fixtures.subject(otherTeacher, "Αρχαία");
        Long theirStudent = fixtures.studentTaking(otherTeacher, otherSubject,
                "theirs@example.gr");
        adjustments.forbid(otherTeacher, theirStudent, otherSubject, PAIR_TIME);

        assertThat(loader.load(teacherId)).isEqualTo(Adjustments.NONE);
        assertThat(loader.load(otherTeacher).forbidden()).hasSize(1);
    }
}
