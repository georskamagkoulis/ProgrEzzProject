package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.DurationInput;
import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import org.springframework.boot.test.context.TestComponent;

/**
 * Builds a teacher's setup and students through the real services, with fixed data.
 *
 * <p>The standard week: Tuesday 16:00 to 21:00 minus 18:00 to 19:00 (tutoring school), and
 * Thursday 17:00 to 20:00. Lessons: 60 minutes alone, 90 in pairs.
 */
@TestComponent
class StudentFixtures {

    private final StudentService students;
    private final WeekService weeks;
    private final LessonSetupService lessons;
    private final RegionFixtures regions;
    private final TeacherService teachers;

    StudentFixtures(StudentService students, WeekService weeks, LessonSetupService lessons,
            RegionFixtures regions, TeacherService teachers) {
        this.teachers = teachers;
        this.students = students;
        this.weeks = weeks;
        this.lessons = lessons;
        this.regions = regions;
    }

    static WindowInput window(DayOfWeek day, String start, String end) {
        return new WindowInput(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    /** Tuesday 16-21 and Thursday 17-20, minus the school on Tuesday 18-19 in Γαλάτσι. */
    void standardSetup(Long teacherId) {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00"),
                        window(DayOfWeek.THURSDAY, "17:00", "20:00")),
                List.of(window(DayOfWeek.TUESDAY, "18:00", "19:00")), List.of(),
                regionId("Γαλάτσι")));
        lessons.replaceDurations(teacherId, new DurationsInput(List.of(
                new DurationInput(1, 60), new DurationInput(2, 90))));
    }

    /** Replaces the week with the standard working hours and no tutoring school. */
    void leaveTheSchool(Long teacherId) {
        weeks.replaceWeek(teacherId, new WeekInput(
                List.of(window(DayOfWeek.TUESDAY, "16:00", "21:00"),
                        window(DayOfWeek.THURSDAY, "17:00", "20:00")),
                List.of(), List.of()));
    }

    /** Adds a subject to the teacher's list. */
    Long subject(Long teacherId, String name) {
        return lessons.addSubject(teacherId, new SubjectInput(name));
    }

    /** Registers a teacher with a fixed name, who works in every ready region. */
    Long teacher(String email) {
        Long teacherId = teachers.register(new TeacherInput("Μαρία", email));
        regions.chooseAllReady(teacherId);
        return teacherId;
    }

    Long regionId(String name) {
        return regions.id(name);
    }

    /** A valid student in Γαλάτσι who takes one subject and wants Tuesday 16:00 to 18:00. */
    StudentInput student(String fullName, String email, Long subjectId) {
        return student(fullName, email, subjectId, "Γαλάτσι");
    }

    /** The same valid student, living in another region. */
    StudentInput student(String fullName, String email, Long subjectId, String region) {
        return new StudentInput(fullName, email, Grade.LYK_C, regionId(region),
                List.of(new EnrollmentInput(subjectId, 2, GroupPreference.EITHER)),
                List.of(window(DayOfWeek.TUESDAY, "16:00", "18:00")), List.of());
    }

    /** Registers a student taking the subject, after making sure the teacher's week exists. */
    Long studentTaking(Long teacherId, Long subjectId, String email) {
        return studentTaking(teacherId, subjectId, email, "Γαλάτσι");
    }

    /** The same, for a student living in another region. */
    Long studentTaking(Long teacherId, Long subjectId, String email, String region) {
        if (weeks.offeredHours(teacherId).isEmpty()) {
            standardSetup(teacherId);
        }
        return students.register(teacherId, student("Μαθητής " + email, email, subjectId, region));
    }
}
