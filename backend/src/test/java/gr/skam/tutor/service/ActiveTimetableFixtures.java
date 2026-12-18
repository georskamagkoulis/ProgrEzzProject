package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.List;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.WeekInput;
import org.springframework.boot.test.context.TestComponent;

/**
 * Teachers with an active timetable: the three students of {@link FourChoiceStudents}, each at
 * their first choice. Άννα Tuesday 16:00, Νίκος Tuesday 17:00, Ελένη Thursday 19:00.
 */
@TestComponent
class ActiveTimetableFixtures {

    private final ScheduleService schedules;
    private final TimetableService timetables;
    private final StudentFixtures fixtures;
    private final StudentService students;
    private final WeekService weeks;

    ActiveTimetableFixtures(ScheduleService schedules, TimetableService timetables,
            StudentFixtures fixtures, StudentService students, WeekService weeks) {
        this.schedules = schedules;
        this.timetables = timetables;
        this.fixtures = fixtures;
        this.students = students;
        this.weeks = weeks;
    }

    /**
     * A teacher's build, its best timetable active.
     *
     * @param teacherId the teacher
     * @param subjectId the subject every student takes
     * @param studentIds the ids of Άννα, Νίκος and Ελένη
     * @param built the build
     */
    record Active(Long teacherId, Long subjectId, List<Long> studentIds,
            TimetableChoices built) {

        Long anna() {
            return studentIds.get(0);
        }

        TimetableLesson lessonOfAnna() {
            return lessonOf(built.best(), anna());
        }

        TimetableLesson lessonOfNikos() {
            return lessonOf(built.best(), studentIds.get(1));
        }

        TimetableLesson lessonOfEleni() {
            return lessonOf(built.best(), studentIds.get(2));
        }

        /** Άννα's lesson in the first alternative, a draft. */
        TimetableLesson draftLessonOfAnna() {
            return lessonOf(built.alternatives().getFirst().timetable(), anna());
        }

        private static TimetableLesson lessonOf(Timetable timetable, Long studentId) {
            return timetable.lessons().stream()
                    .filter(lesson -> lesson.students().getFirst().studentId()
                            .equals(studentId))
                    .findFirst()
                    .orElseThrow();
        }
    }

    /** Registers a teacher with the three students, builds, and activates the best. */
    Active activate(String email) {
        Long teacherId = fixtures.teacher(email);
        fixtures.standardSetup(teacherId);
        Long subjectId = fixtures.subject(teacherId, "Αρχαία");
        List<Long> studentIds = FourChoiceStudents.register(students, teacherId, subjectId,
                fixtures.regionId("Γαλάτσι"));
        TimetableChoices built = schedules.generate(teacherId);
        timetables.activate(teacherId, built.best().id());
        return new Active(teacherId, subjectId, studentIds, built);
    }

    /** Keeps the working hours, drops the school, and adds Sunday 11:00 to 13:00 as spare. */
    void addSpareHoursOnSunday(Long teacherId) {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(StudentFixtures.window(DayOfWeek.TUESDAY, "16:00", "21:00"),
                        StudentFixtures.window(DayOfWeek.THURSDAY, "17:00", "20:00")),
                List.of(),
                List.of(StudentFixtures.window(DayOfWeek.SUNDAY, "11:00", "13:00"))));
    }

    static CancellationInput withMakeUp(TimetableLesson lesson) {
        return new CancellationInput(lesson.id(), true);
    }

    static CancellationInput withoutMakeUp(TimetableLesson lesson) {
        return new CancellationInput(lesson.id(), false);
    }
}
