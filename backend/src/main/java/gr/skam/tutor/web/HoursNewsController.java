package gr.skam.tutor.web;

import gr.skam.tutor.dto.HoursNews;
import gr.skam.tutor.dto.SeenHoursNews;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.service.HoursNewsService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The "send the hours to the students" button; both answer 404 without a timetable in use. */
@RestController
@RequestMapping("/api/timetables/active/emails")
class HoursNewsController {

    private final HoursNewsService hoursNews;

    HoursNewsController(HoursNewsService hoursNews) {
        this.hoursNews = hoursNews;
    }

    /** Who would get an email now, and who cannot. */
    @GetMapping
    HoursNews news(@AuthenticationPrincipal SignedInTeacher teacher) {
        return hoursNews.news(teacher.teacherId());
    }

    /**
     * Accepted, not sent: the emails leave within seconds, or later if the mail server is down.
     * 409 {@code CHANGED_MEANWHILE} if the students to email are not those the teacher saw.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    void send(@AuthenticationPrincipal SignedInTeacher teacher,
            @Valid @RequestBody SeenHoursNews seen) {
        hoursNews.send(teacher.teacherId(), seen);
    }
}
