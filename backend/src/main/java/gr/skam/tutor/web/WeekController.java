package gr.skam.tutor.web;

import java.time.LocalDate;

import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.ConfirmationInput;
import gr.skam.tutor.dto.ReadinessReport;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.dto.TeachingWeek;
import gr.skam.tutor.service.ReadinessService;
import gr.skam.tutor.service.RearrangementService;
import gr.skam.tutor.service.TeachingWeekService;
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
 * Single weeks of the timetable in use, and cancellations in two steps: a proposal, which
 * saves nothing, and its confirmation. Everything is 404 until the teacher uses a timetable.
 */
@RestController
@RequestMapping("/api/weeks")
class WeekController {

    private final TeachingWeekService weeks;
    private final RearrangementService rearrangements;
    private final ReadinessService readiness;

    WeekController(TeachingWeekService weeks, RearrangementService rearrangements,
            ReadinessService readiness) {
        this.weeks = weeks;
        this.rearrangements = rearrangements;
        this.readiness = readiness;
    }

    /** By the server's clock: the app does not ask the phone what day it is. */
    @GetMapping("/current")
    TeachingWeek current(@AuthenticationPrincipal SignedInTeacher teacher) {
        return weeks.currentWeek(teacher.teacherId());
    }

    @GetMapping("/{weekStart}")
    TeachingWeek week(@AuthenticationPrincipal SignedInTeacher teacher,
            @PathVariable LocalDate weekStart) {
        return weeks.week(teacher.teacherId(), weekStart);
    }

    /** What a proposal still needs, after 409 {@code NOT_READY}. */
    @GetMapping("/readiness")
    ReadinessReport whatIsMissing(@AuthenticationPrincipal SignedInTeacher teacher) {
        return readiness.checkActiveTimetable(teacher.teacherId());
    }

    /**
     * Answers with the week after the cancellations; the engine takes well under a second.
     * 409 {@code NO_WEEK_FOUND} if the timetable itself no longer obeys today's data, and 429 if
     * the solver is busy.
     */
    @PostMapping("/proposals")
    RearrangedWeek propose(@AuthenticationPrincipal SignedInTeacher teacher,
            @RequestBody CancellationsInput input) {
        return rearrangements.rearrange(teacher.teacherId(), input);
    }

    /** 409 {@code CHANGED_MEANWHILE} if the proposal would be another one now; 429 as above. */
    @PostMapping("/changes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(@AuthenticationPrincipal SignedInTeacher teacher,
            @Valid @RequestBody ConfirmationInput input) {
        rearrangements.confirm(teacher.teacherId(), input.request(), input.seen());
    }

    @DeleteMapping("/{weekStart}/changes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void undo(@AuthenticationPrincipal SignedInTeacher teacher,
            @PathVariable LocalDate weekStart) {
        weeks.undo(teacher.teacherId(), weekStart);
    }
}
