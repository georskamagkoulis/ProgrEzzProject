package gr.skam.tutor.service;

import java.util.List;
import java.util.OptionalInt;

import gr.skam.tutor.dto.StudentFormView;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Component;

/** Gathers the choices of a teacher's form. Runs inside the caller's transaction. */
@Component
class StudentFormReader {

    private final TeacherRepository teachers;
    private final WeekService weeks;
    private final LessonSetupService lessons;
    private final TravelService travel;

    StudentFormReader(TeacherRepository teachers, WeekService weeks, LessonSetupService lessons,
            TravelService travel) {
        this.teachers = teachers;
        this.weeks = weeks;
        this.lessons = lessons;
        this.travel = travel;
    }

    StudentFormView read(Long teacherId) {
        OptionalInt shortest = lessons.shortestLessonMinutes(teacherId);
        return new StudentFormView(Teachers.require(teachers, teacherId).getDisplayName(),
                windows(weeks.offeredHours(teacherId)), windows(weeks.spareHours(teacherId)),
                lessons.subjects(teacherId), travel.regions(),
                shortest.isPresent() ? shortest.getAsInt() : null);
    }

    private static List<WindowInput> windows(List<WeeklyInterval> hours) {
        return hours.stream().map(WindowInput::of).toList();
    }
}
