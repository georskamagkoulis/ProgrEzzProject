package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.DurationInput;
import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.entity.LessonDuration;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.SubjectInUseException;
import gr.skam.tutor.repository.LessonDurationRepository;
import gr.skam.tutor.repository.SubjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ServiceTestConfig.problemsOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(ServiceTestConfig.class)
class LessonSetupServiceTest {

    private final LessonSetupService service;
    private final TeacherService teachers;
    private final StudentFixtures fixtures;
    private final LessonDurationRepository durations;
    private final SubjectRepository subjects;

    private Long teacherId;

    LessonSetupServiceTest(LessonSetupService service, TeacherService teachers,
            StudentFixtures fixtures, LessonDurationRepository durations,
            SubjectRepository subjects) {
        this.service = service;
        this.teachers = teachers;
        this.fixtures = fixtures;
        this.durations = durations;
        this.subjects = subjects;
    }

    @BeforeEach
    void createTeacher() {
        teacherId = teachers.register(new TeacherInput("Μαρία", "maria@example.gr"));
    }

    private List<Integer> savedMinutes() {
        return durations.findByTeacherIdOrderByGroupSizeAsc(teacherId).stream()
                .map(LessonDuration::getMinutes)
                .toList();
    }

    @Test
    void newDurationsReplaceTheOldOnes() {
        service.replaceDurations(teacherId, new DurationsInput(List.of(
                new DurationInput(1, 60), new DurationInput(2, 90))));
        service.replaceDurations(teacherId, new DurationsInput(List.of(
                new DurationInput(2, 120), new DurationInput(1, 45),
                new DurationInput(3, 120))));

        assertThat(savedMinutes()).containsExactly(45, 120, 120);
    }

    @Test
    void groupSizesMustRunFromOneWithoutGaps() {
        DurationsInput gap = new DurationsInput(List.of(
                new DurationInput(1, 60), new DurationInput(3, 90)));

        assertThat(problemsOf(() -> service.replaceDurations(teacherId, gap))).containsExactly(
                new DataProblem("durations", ProblemCode.NOT_CONSECUTIVE_FROM_ONE));
    }

    @Test
    void reportsOffStepMinutesRepeatedSizesAndRangesTogether() {
        DurationsInput input = new DurationsInput(List.of(
                new DurationInput(1, 50), new DurationInput(1, 60), new DurationInput(7, 300)));

        assertThat(problemsOf(() -> service.replaceDurations(teacherId, input)))
                .containsExactly(
                        new DataProblem("durations[2].groupSize", ProblemCode.OUT_OF_RANGE),
                        new DataProblem("durations[2].minutes", ProblemCode.OUT_OF_RANGE),
                        new DataProblem("durations[0].minutes", ProblemCode.NOT_ON_QUARTER_HOUR),
                        new DataProblem("durations[1].groupSize", ProblemCode.DUPLICATE),
                        new DataProblem("durations", ProblemCode.NOT_CONSECUTIVE_FROM_ONE));
        assertThat(savedMinutes()).isEmpty();
    }

    @Test
    void subjectNamesAreTrimmedAndUniquePerTeacher() {
        service.addSubject(teacherId, new SubjectInput(" Αρχαία "));
        Long otherTeacher = teachers.register(new TeacherInput("Νίκος", "nikos@example.gr"));

        assertThat(problemsOf(() -> service.addSubject(teacherId, new SubjectInput("Αρχαία"))))
                .containsExactly(new DataProblem("name", ProblemCode.DUPLICATE));
        assertThat(service.addSubject(otherTeacher, new SubjectInput("Αρχαία"))).isNotNull();
    }

    @Test
    void theThirtyFirstSubjectIsRefusedUntilOneIsDeleted() {
        Long first = service.addSubject(teacherId, new SubjectInput("Μάθημα 1"));
        for (int i = 2; i <= 30; i++) {
            service.addSubject(teacherId, new SubjectInput("Μάθημα " + i));
        }

        assertThat(problemsOf(() -> service.addSubject(teacherId, new SubjectInput("Φυσική"))))
                .containsExactly(new DataProblem("subjects", ProblemCode.TOO_LONG));

        service.deleteSubject(teacherId, first);
        assertThat(service.addSubject(teacherId, new SubjectInput("Φυσική"))).isNotNull();
    }

    @Test
    void aSubjectWithoutStudentsCanBeDeleted() {
        Long subjectId = service.addSubject(teacherId, new SubjectInput("Φυσική"));

        service.deleteSubject(teacherId, subjectId);

        assertThat(subjects.findById(subjectId)).isEmpty();
    }

    @Test
    void aSubjectWithStudentsIsKept() {
        Long subjectId = service.addSubject(teacherId, new SubjectInput("Αρχαία"));
        fixtures.studentTaking(teacherId, subjectId, "anna@example.gr");
        fixtures.studentTaking(teacherId, subjectId, "petros@example.gr");

        assertThatThrownBy(() -> service.deleteSubject(teacherId, subjectId))
                .isInstanceOfSatisfying(SubjectInUseException.class,
                        thrown -> assertThat(thrown.getStudents()).isEqualTo(2L));
        assertThat(subjects.findById(subjectId)).isPresent();
    }

    @Test
    void aMissingValueIsRequiredNotZero() {
        DurationsInput input = new DurationsInput(List.of(new DurationInput(1, null)));

        assertThat(problemsOf(() -> service.replaceDurations(teacherId, input)))
                .containsExactly(new DataProblem("durations[0].minutes", ProblemCode.REQUIRED));
    }

    @Test
    void theShortestLessonIsTheMinimumOfAllSizes() {
        assertThat(service.shortestLessonMinutes(teacherId)).isEmpty();

        service.replaceDurations(teacherId, new DurationsInput(List.of(
                new DurationInput(1, 90), new DurationInput(2, 60))));

        assertThat(service.shortestLessonMinutes(teacherId)).hasValue(60);
    }

    @Test
    void anUnknownSubjectIsNotFound() {
        assertThatThrownBy(() -> service.deleteSubject(teacherId, -1L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void anotherTeachersSubjectIsNotFound() {
        Long subjectId = service.addSubject(teacherId, new SubjectInput("Αρχαία"));
        Long otherTeacher = teachers.register(new TeacherInput("Νίκος", "nikos@example.gr"));

        assertThatThrownBy(() -> service.deleteSubject(otherTeacher, subjectId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(subjects.findById(subjectId)).isPresent();
    }
}
