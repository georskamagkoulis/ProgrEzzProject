package gr.skam.tutor.web;

import gr.skam.tutor.dto.AdjustmentList;
import gr.skam.tutor.dto.CreatedId;
import gr.skam.tutor.dto.LessonChoice;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.service.AssistantService;
import jakarta.validation.Valid;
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

/**
 * What the teacher asks of the next timetables: lessons to keep where they are, and times to
 * avoid. Nothing is built here; a change holds from the next press of "make timetable".
 */
@RestController
@RequestMapping("/api/adjustments")
class AdjustmentController {

    private final AssistantService assistant;

    AdjustmentController(AssistantService assistant) {
        this.assistant = assistant;
    }

    @GetMapping
    AdjustmentList list(@AuthenticationPrincipal SignedInTeacher teacher) {
        return assistant.list(teacher.teacherId());
    }

    /** Removes them all; with none, still 204. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clear(@AuthenticationPrincipal SignedInTeacher teacher) {
        assistant.clear(teacher.teacherId());
    }

    /**
     * Answers with the lock's id, the same one if the lesson was locked already, such as after
     * a double press. 409 {@code CHANGED_MEANWHILE} if a student of the lesson was erased.
     */
    @PostMapping("/locks")
    @ResponseStatus(HttpStatus.CREATED)
    CreatedId lock(@AuthenticationPrincipal SignedInTeacher teacher,
            @Valid @RequestBody LessonChoice lesson) {
        return new CreatedId(assistant.lock(teacher.teacherId(), lesson.lessonId()));
    }

    @DeleteMapping("/locks/{lockId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unlock(@AuthenticationPrincipal SignedInTeacher teacher, @PathVariable Long lockId) {
        assistant.unlock(teacher.teacherId(), lockId);
    }

    /** Without an id in the answer: a group's lesson makes one forbidden time per student. */
    @PostMapping("/forbidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forbid(@AuthenticationPrincipal SignedInTeacher teacher,
            @Valid @RequestBody LessonChoice lesson) {
        assistant.forbid(teacher.teacherId(), lesson.lessonId());
    }

    @DeleteMapping("/forbidden/{forbiddenId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void allow(@AuthenticationPrincipal SignedInTeacher teacher, @PathVariable Long forbiddenId) {
        assistant.allow(teacher.teacherId(), forbiddenId);
    }
}
