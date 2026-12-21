package gr.skam.tutor.web;

import gr.skam.tutor.dto.BuildStatus;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.service.TimetableBuilds;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The "make timetable" button in two steps: a press answers 202 at once, and the app asks
 * {@code GET /build} every few seconds until the work is no longer under way.
 */
@RestController
@RequestMapping("/api/timetables")
class TimetableController {

    private final TimetableBuilds builds;

    TimetableController(TimetableBuilds builds) {
        this.builds = builds;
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

    /** 404 if the teacher started nothing since the server started. */
    @GetMapping("/build")
    BuildStatus latest(@AuthenticationPrincipal SignedInTeacher teacher) {
        Long teacherId = teacher.teacherId();
        return builds.latest(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("build of " + teacherId));
    }
}
