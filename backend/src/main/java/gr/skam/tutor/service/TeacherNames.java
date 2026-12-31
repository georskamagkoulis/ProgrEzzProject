package gr.skam.tutor.service;

import java.util.stream.Collectors;

import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.Subject;
import gr.skam.tutor.repository.RegionRepository;
import gr.skam.tutor.repository.SubjectRepository;
import org.springframework.stereotype.Component;

/** Looks up the names that go on ids before they are shown. Runs in the caller's transaction. */
@Component
class TeacherNames {

    private final StudentService students;
    private final SubjectRepository subjects;
    private final RegionRepository regions;

    TeacherNames(StudentService students, SubjectRepository subjects, RegionRepository regions) {
        this.students = students;
        this.subjects = subjects;
        this.regions = regions;
    }

    /**
     * Reads the names of a teacher's students and subjects, and of the regions the
     * teacher may see.
     *
     * @param teacherId the teacher
     * @return the names; empty for the students and subjects of an unknown teacher
     */
    NameBook of(Long teacherId) {
        return new NameBook(
                students.list(teacherId).stream()
                        .collect(Collectors.toMap(StudentSummary::id, StudentSummary::fullName)),
                subjects.findByTeacherIdOrderByNameAsc(teacherId).stream()
                        .collect(Collectors.toMap(Subject::getId, Subject::getName)),
                regions.findVisibleTo(teacherId).stream()
                        .collect(Collectors.toMap(Region::getId, Region::getName)));
    }
}
