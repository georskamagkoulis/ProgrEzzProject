package gr.skam.tutor.web;

import gr.skam.tutor.dto.FormAnswer;
import gr.skam.tutor.dto.StudentAnswer;
import gr.skam.tutor.dto.StudentFormView;
import gr.skam.tutor.service.StudentFormService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The student form, open to anyone with a link. A personal link opens a student's data, so its
 * secret travels in a header: servers and proxies write paths to their logs, not headers.
 */
@RestController
@RequestMapping("/api")
class StudentFormController {

    private static final String ANSWER_TOKEN = "X-Answer-Token";

    private final StudentFormService forms;

    StudentFormController(StudentFormService forms) {
        this.forms = forms;
    }

    @GetMapping("/form/{token}")
    StudentFormView form(@PathVariable String token) {
        return forms.form(token);
    }

    /** The personal link goes only to the email, and the answer is the same for every email. */
    @PostMapping("/form/{token}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void submit(@PathVariable String token, @Valid @RequestBody FormAnswer answer) {
        forms.submit(token, answer);
    }

    @GetMapping("/answer")
    StudentAnswer answer(@RequestHeader(ANSWER_TOKEN) String token) {
        return forms.answer(token);
    }

    @PutMapping("/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(@RequestHeader(ANSWER_TOKEN) String token,
            @Valid @RequestBody FormAnswer answer) {
        forms.change(token, answer);
    }

    /** Not done by opening the link: mail programs open links by themselves, to check them. */
    @PostMapping("/answer/email-confirmation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirmEmail(@RequestHeader(ANSWER_TOKEN) String token) {
        forms.confirmEmail(token);
    }
}
