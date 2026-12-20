package gr.skam.tutor.web;

import java.util.List;

import gr.skam.tutor.dto.CreatedId;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.SubjectOption;
import gr.skam.tutor.service.LessonSetupService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The subjects a teacher teaches. */
@RestController
@RequestMapping("/api/subjects")
class SubjectController {

    private final LessonSetupService lessons;

    SubjectController(LessonSetupService lessons) {
        this.lessons = lessons;
    }

    @GetMapping
    List<SubjectOption> list(@AuthenticationPrincipal SignedInTeacher teacher) {
        return lessons.subjects(teacher.teacherId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedId add(@AuthenticationPrincipal SignedInTeacher teacher,
            @RequestBody SubjectInput input) {
        return new CreatedId(lessons.addSubject(teacher.teacherId(), input));
    }

    /** 409 while students take it: nobody loses a subject by accident. */
    @DeleteMapping("/{subjectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal SignedInTeacher teacher, @PathVariable Long subjectId) {
        lessons.deleteSubject(teacher.teacherId(), subjectId);
    }
}
