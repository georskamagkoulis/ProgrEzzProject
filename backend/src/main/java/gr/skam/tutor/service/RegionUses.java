package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.StudentForm;
import gr.skam.tutor.exception.RegionUse;
import gr.skam.tutor.repository.SavedLessonRepository;
import gr.skam.tutor.repository.StudentFormRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TeacherRegionRepository;
import org.springframework.stereotype.Component;

/** Finds what needs one of a teacher's regions. Runs inside the caller's transaction. */
@Component
class RegionUses {

    private final StudentRepository students;
    private final WeekService weeks;
    private final SavedLessonRepository savedLessons;
    private final StudentFormRepository forms;
    private final TeacherRegionRepository choices;

    RegionUses(StudentRepository students, WeekService weeks, SavedLessonRepository savedLessons,
            StudentFormRepository forms, TeacherRegionRepository choices) {
        this.students = students;
        this.weeks = weeks;
        this.savedLessons = savedLessons;
        this.forms = forms;
        this.choices = choices;
    }

    RegionUse of(Long teacherId, Long regionId) {
        List<String> living = students.findByTeacherIdOrderByContactFullNameAsc(teacherId)
                .stream()
                .filter(student -> student.getRegionId().equals(regionId))
                .map(Student::getFullName)
                .sorted(GreekOrder.names())
                .toList();
        boolean school = weeks.schoolRegion(teacherId)
                .map(RegionOption::id)
                .filter(regionId::equals)
                .isPresent();
        // Also of a student who moved since: a week of that timetable needs the trips there.
        boolean timetable = savedLessons.existsInRegion(teacherId, regionId);
        boolean lastOfOpenForm = choices.findRegions(teacherId).size() == 1
                && forms.findById(teacherId).filter(StudentForm::isOpen).isPresent();
        return new RegionUse(living, school, timetable, lastOfOpenForm);
    }
}
