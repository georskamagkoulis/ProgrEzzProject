package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.List;
import java.util.stream.Stream;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import org.springframework.boot.test.context.TestComponent;

/**
 * Teachers with an active timetable: the three students of {@link FourChoiceStudents}, each at
 * their first choice. Άννα Tuesday 16:00, Νίκος Tuesday 17:00, Ελένη Thursday 19:00.
 */
@TestComponent
class ActiveTimetableFixtures {

    private static final String REGION = "Γαλάτσι";

    private static final WindowInput TUESDAY = StudentFixtures.window(
            DayOfWeek.TUESDAY, "16:00", "21:00");
    private static final WindowInput THURSDAY = StudentFixtures.window(
            DayOfWeek.THURSDAY, "17:00", "20:00");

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
                fixtures.regionId(REGION));
        TimetableChoices built = schedules.generate(teacherId);
        timetables.activate(teacherId, built.best().id());
        return new Active(teacherId, subjectId, studentIds, built);
    }

    /** The region of every student here. */
    Long regionId() {
        return fixtures.regionId(REGION);
    }

    /** Keeps the working hours, drops the school, and adds Sunday 11:00 to 13:00 as spare. */
    void addSpareHoursOnSunday(Long teacherId) {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(TUESDAY, THURSDAY),
                List.of(),
                List.of(StudentFixtures.window(DayOfWeek.SUNDAY, "11:00", "13:00"))));
    }

    /** The teacher no longer works on Tuesdays: the students' Tuesday preferences are stale. */
    void stopTuesdays(Long teacherId) {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(THURSDAY),
                List.of(), List.of()));
    }

    /** The tutoring school changes its hours to Thursday 19:00 to 20:00, where Ελένη is. */
    void moveTheSchoolOntoThursdayAtSeven(Long teacherId) {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(TUESDAY, THURSDAY),
                List.of(StudentFixtures.window(DayOfWeek.THURSDAY, "19:00", "20:00")), List.of(),
                fixtures.regionId(REGION)));
    }

    /** The tutoring school moves to a region without travel times: the routes are unknown. */
    void moveTheSchoolFarAway(Long teacherId) {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(TUESDAY, THURSDAY),
                List.of(StudentFixtures.window(DayOfWeek.FRIDAY, "18:00", "19:00")), List.of(),
                fixtures.regionId("Νέο Ηράκλειο")));
    }

    /**
     * Another teacher, with the Sunday hours of {@link #addSpareHoursOnSunday} and one active
     * lesson: Μάνος alone, who prefers only Tuesday 16:00 to 17:00 and could come on Sunday
     * 12:00 to 13:00 for a lesson made up.
     */
    Active activateOneWithSpareHours(String email) {
        Long teacherId = fixtures.teacher(email);
        fixtures.standardSetup(teacherId);
        addSpareHoursOnSunday(teacherId);
        Long subjectId = fixtures.subject(teacherId, "Αρχαία");
        Long manos = students.register(teacherId, new StudentInput("Μάνος", "manos@example.gr",
                Grade.LYK_B, fixtures.regionId(REGION),
                List.of(new EnrollmentInput(subjectId, 1, GroupPreference.ALONE)),
                List.of(StudentFixtures.window(DayOfWeek.TUESDAY, "16:00", "17:00")),
                List.of(StudentFixtures.window(DayOfWeek.SUNDAY, "12:00", "13:00"))));
        TimetableChoices built = schedules.generate(teacherId);
        timetables.activate(teacherId, built.best().id());
        return new Active(teacherId, subjectId, List.of(manos), built);
    }

    /**
     * Another teacher, with two students who prefer Tuesday 16:00 to 18:00 and then Thursday
     * 17:00 to 20:00: together in one lesson of 90 minutes, or each alone, one after the other.
     */
    Active activateTwo(String email, GroupPreference grouping) {
        Long teacherId = fixtures.teacher(email);
        fixtures.standardSetup(teacherId);
        Long subjectId = fixtures.subject(teacherId, "Αρχαία");
        List<Long> studentIds = Stream.of("zoi", "ilias")
                .map(name -> students.register(teacherId, new StudentInput(name,
                        name + "@example.gr", Grade.LYK_B,
                        fixtures.regionId(REGION),
                        List.of(new EnrollmentInput(subjectId, 1, grouping)),
                        List.of(StudentFixtures.window(DayOfWeek.TUESDAY, "16:00", "18:00"),
                                THURSDAY), List.of())))
                .toList();
        TimetableChoices built = schedules.generate(teacherId);
        timetables.activate(teacherId, built.best().id());
        return new Active(teacherId, subjectId, studentIds, built);
    }

    static CancellationInput withMakeUp(TimetableLesson lesson) {
        return new CancellationInput(lesson.id(), true);
    }

    static CancellationInput withoutMakeUp(TimetableLesson lesson) {
        return new CancellationInput(lesson.id(), false);
    }
}
