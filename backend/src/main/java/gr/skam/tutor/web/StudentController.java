package gr.skam.tutor.web;

import java.util.List;

import gr.skam.tutor.dto.AnswerLink;
import gr.skam.tutor.dto.CreatedId;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.dto.StudentsToDelete;
import gr.skam.tutor.service.StudentFormService;
import gr.skam.tutor.service.StudentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A teacher's students. Another teacher's student answers 404, like one that never was. */
@RestController
@RequestMapping("/api/students")
class StudentController {

    private final StudentService students;
    private final StudentFormService forms;

    StudentController(StudentService students, StudentFormService forms) {
        this.students = students;
        this.forms = forms;
    }

    @GetMapping
    List<StudentSummary> list(@AuthenticationPrincipal SignedInTeacher teacher) {
        return students.list(teacher.teacherId());
    }

    @GetMapping("/{studentId}")
    StudentInput details(@AuthenticationPrincipal SignedInTeacher teacher,
            @PathVariable Long studentId) {
        return students.details(teacher.teacherId(), studentId);
    }

    /** For a student who cannot fill in the form themselves. 409 {@code FORM_FULL} at the limit. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedId add(@AuthenticationPrincipal SignedInTeacher teacher,
            @RequestBody StudentInput input) {
        return new CreatedId(students.register(teacher.teacherId(), input));
    }

    /** The teacher's correction of a student's data, the region included. */
    @PutMapping("/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@AuthenticationPrincipal SignedInTeacher teacher, @PathVariable Long studentId,
            @RequestBody StudentInput input) {
        students.update(teacher.teacherId(), studentId, input);
    }

    /** A new personal link, for the teacher to hand over; the old one stops working. */
    @PostMapping("/{studentId}/answer-link")
    AnswerLink renewAnswerLink(@AuthenticationPrincipal SignedInTeacher teacher,
            @PathVariable Long studentId) {
        return forms.renewAnswerLink(teacher.teacherId(), studentId);
    }

    /**
     * The same, emailed to the student: accepted, as it leaves a little later. 429 after too
     * many in a day.
     */
    @PostMapping("/{studentId}/answer-link/email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void emailAnswerLink(@AuthenticationPrincipal SignedInTeacher teacher,
            @PathVariable Long studentId) {
        forms.emailAnswerLink(teacher.teacherId(), studentId);
    }

    /** Deletes everything stored about the student (GDPR). */
    @DeleteMapping("/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal SignedInTeacher teacher, @PathVariable Long studentId) {
        students.delete(teacher.teacherId(), studentId);
    }

    /**
     * The same for several students, all or none. Not a DELETE, whose body proxies may drop.
     * Those already deleted are skipped, so it can be sent again.
     */
    @PostMapping("/deletions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAll(@AuthenticationPrincipal SignedInTeacher teacher,
            @Valid @RequestBody StudentsToDelete chosen) {
        students.deleteAll(teacher.teacherId(), chosen.studentIds());
    }
}
