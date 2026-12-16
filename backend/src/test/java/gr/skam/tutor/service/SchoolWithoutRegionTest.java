package gr.skam.tutor.service;

import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.repository.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A teacher with school hours but no school region: the week service never stores that, but
 * data from before the region existed can. The readiness report must say so, so that the
 * button is never pressed on such data.
 */
@DataJpaTest
@Import(ServiceTestConfig.class)
class SchoolWithoutRegionTest {

    private final ReadinessService readiness;
    private final ScheduleProblemLoader loader;
    private final StudentFixtures fixtures;
    private final LessonSetupService lessons;
    private final TeacherRepository teacherRecords;

    private Long teacherId;

    SchoolWithoutRegionTest(ReadinessService readiness, ScheduleProblemLoader loader,
            StudentFixtures fixtures, LessonSetupService lessons,
            TeacherRepository teacherRecords) {
        this.readiness = readiness;
        this.loader = loader;
        this.fixtures = fixtures;
        this.lessons = lessons;
        this.teacherRecords = teacherRecords;
    }

    @BeforeEach
    void setUpTeacherWithoutSchoolRegion() {
        teacherId = fixtures.teacher("maria@example.gr");
        Long subjectId = lessons.addSubject(teacherId, new SubjectInput("Αρχαία"));
        fixtures.studentTaking(teacherId, subjectId, "anna@example.gr");
        // As data stored before the school region existed.
        teacherRecords.findById(teacherId).ifPresent(Teacher::leaveSchool);
    }

    @Test
    void theReadinessReportAsksForTheSchoolsRegion() {
        assertThat(readiness.check(teacherId).schoolRegionMissing()).isTrue();
        assertThat(readiness.check(teacherId).isReady()).isFalse();
    }

    @Test
    void theLoaderRefusesToGuessTheSchoolsRegion() {
        assertThatThrownBy(() -> loader.load(teacherId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("without a school region");
    }
}
