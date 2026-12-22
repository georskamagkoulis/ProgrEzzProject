package gr.skam.tutor.web;

import gr.skam.tutor.dto.ActivationInput;
import gr.skam.tutor.dto.BuildStatus;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.service.TimetableBuilds;
import gr.skam.tutor.service.TimetableService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The "make timetable" button in two steps: a press answers 202 at once, and the app asks
 * {@code GET /build} every few seconds until the work is no longer under way. Then the
 * teacher chooses the timetable to use.
 */
@RestController
@RequestMapping("/api/timetables")
class TimetableController {

    private final TimetableBuilds builds;
    private final TimetableService timetables;

    TimetableController(TimetableBuilds builds, TimetableService timetables) {
        this.builds = builds;
        this.timetables = timetables;
    }

    /** 409 {@code NOT_READY} at once if data is missing; see {@code GET /api/readiness}. */
    @PostMapping("/build")
    @ResponseStatus(HttpStatus.ACCEPTED)
    BuildStatus build(@AuthenticationPrincipal SignedInTeacher teacher) {
        return builds.start(teacher.teacherId());
    }

    /** One more alternative of the latest build; its result comes the same way. */
    @PostMapping("/another")
    @ResponseStatus(HttpStatus.ACCEPTED)
    BuildStatus another(@AuthenticationPrincipal SignedInTeacher teacher) {
        return builds.startAnother(teacher.teacherId());
    }

    /** The latest build as saved; 404 if the teacher never built one. */
    @GetMapping("/drafts")
    TimetableChoices drafts(@AuthenticationPrincipal SignedInTeacher teacher) {
        Long teacherId = teacher.teacherId();
        return builds.saved(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("build of " + teacherId));
    }

    /** The timetable in use; 404 until the teacher chooses one. */
    @GetMapping("/active")
    Timetable active(@AuthenticationPrincipal SignedInTeacher teacher) {
        Long teacherId = teacher.teacherId();
        return timetables.active(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("active of " + teacherId));
    }

    /** 409 {@code NEEDS_REBUILD} for a timetable that needs rebuilding, until accepted. */
    @PutMapping("/active")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void activate(@AuthenticationPrincipal SignedInTeacher teacher,
            @Valid @RequestBody ActivationInput choice) {
        timetables.activate(teacher.teacherId(), choice.timetableId(), choice.rebuildAccepted());
    }

    /** 404 if the teacher started nothing since the server started. */
    @GetMapping("/build")
    BuildStatus latest(@AuthenticationPrincipal SignedInTeacher teacher) {
        Long teacherId = teacher.teacherId();
        return builds.latest(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("build of " + teacherId));
    }
}
