package gr.skam.tutor.web;

import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.dto.TeacherProfile;
import gr.skam.tutor.service.TeacherService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in teacher's own account. */
@RestController
class AccountController {

    private final TeacherService teachers;

    AccountController(TeacherService teachers) {
        this.teachers = teachers;
    }

    @GetMapping("/api/me")
    TeacherProfile me(@AuthenticationPrincipal SignedInTeacher teacher) {
        return teachers.profile(teacher.teacherId());
    }
}
