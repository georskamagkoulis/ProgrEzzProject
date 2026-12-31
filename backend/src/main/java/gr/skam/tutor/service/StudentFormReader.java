package gr.skam.tutor.service;

import java.util.List;
import java.util.OptionalInt;

import gr.skam.tutor.dto.RegionOption;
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
    private final RegionService regions;

    StudentFormReader(TeacherRepository teachers, WeekService weeks, LessonSetupService lessons,
            RegionService regions) {
        this.teachers = teachers;
        this.weeks = weeks;
        this.lessons = lessons;
        this.regions = regions;
    }

    StudentFormView read(Long teacherId) {
        OptionalInt shortest = lessons.shortestLessonMinutes(teacherId);
        return new StudentFormView(Teachers.require(teachers, teacherId).getDisplayName(),
                windows(weeks.offeredHours(teacherId)), windows(weeks.spareHours(teacherId)),
                lessons.subjects(teacherId), regionsOf(teacherId),
                shortest.isPresent() ? shortest.getAsInt() : null);
    }

    private List<RegionOption> regionsOf(Long teacherId) {
        return regions.regions(teacherId).stream()
                .map(region -> new RegionOption(region.id(), region.name()))
                .toList();
    }

    private static List<WindowInput> windows(List<WeeklyInterval> hours) {
        return hours.stream().map(WindowInput::of).toList();
    }
}
