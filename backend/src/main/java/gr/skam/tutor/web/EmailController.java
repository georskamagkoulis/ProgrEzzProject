package gr.skam.tutor.web;

import java.util.List;

import gr.skam.tutor.dto.SeenWeekNews;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.dto.UnsentEmail;
import gr.skam.tutor.dto.WeekNews;
import gr.skam.tutor.service.UnsentEmails;
import gr.skam.tutor.service.WeekNewsService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Emails with the changes of single weeks, and the emails of any kind that did not leave. */
@RestController
@RequestMapping("/api/emails")
class EmailController {

    private final WeekNewsService weekNews;
    private final UnsentEmails unsentEmails;

    EmailController(WeekNewsService weekNews, UnsentEmails unsentEmails) {
        this.weekNews = weekNews;
        this.unsentEmails = unsentEmails;
    }

    /** The weeks with somebody to tell, each with who would get an email and who cannot. */
    @GetMapping("/weeks")
    List<WeekNews> weeks(@AuthenticationPrincipal SignedInTeacher teacher) {
        return weekNews.news(teacher.teacherId());
    }

    /**
     * Accepted, not sent, for one week. 409 {@code CHANGED_MEANWHILE} if the students to email
     * are not those the teacher saw.
     */
    @PostMapping("/weeks")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void send(@AuthenticationPrincipal SignedInTeacher teacher,
            @Valid @RequestBody SeenWeekNews seen) {
        weekNews.send(teacher.teacherId(), seen);
    }

    @GetMapping("/unsent")
    List<UnsentEmail> unsent(@AuthenticationPrincipal SignedInTeacher teacher) {
        return unsentEmails.of(teacher.teacherId());
    }
}
