package gr.skam.tutor.web;

import gr.skam.tutor.dto.FormLink;
import gr.skam.tutor.dto.FormState;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.service.FormLinkService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The link a teacher sends to students. */
@RestController
@RequestMapping("/api/form-link")
class FormLinkController {

    private final FormLinkService links;

    FormLinkController(FormLinkService links) {
        this.links = links;
    }

    @GetMapping
    FormLink link(@AuthenticationPrincipal SignedInTeacher teacher) {
        return links.link(teacher.teacherId());
    }

    /** Opens or closes the form; opening it the first time makes the link. */
    @PutMapping
    FormLink accept(@AuthenticationPrincipal SignedInTeacher teacher,
            @Valid @RequestBody FormState state) {
        return links.accept(teacher.teacherId(), state.open());
    }

    /** A new link; the old one stops working. */
    @PostMapping("/renewal")
    FormLink renew(@AuthenticationPrincipal SignedInTeacher teacher) {
        return links.renew(teacher.teacherId());
    }
}
