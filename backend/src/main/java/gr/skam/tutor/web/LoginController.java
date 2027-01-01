package gr.skam.tutor.web;

import java.util.Optional;

import gr.skam.tutor.dto.GoogleLoginRequest;
import gr.skam.tutor.dto.LoginAnswer;
import gr.skam.tutor.dto.LoginCodeAnswer;
import gr.skam.tutor.dto.LoginCodeRequest;
import gr.skam.tutor.dto.LoginRequest;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.service.GoogleLoginService;
import gr.skam.tutor.service.LoginService;
import gr.skam.tutor.service.SessionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Signing in and out. */
@RestController
@RequestMapping("/api")
class LoginController {

    private final LoginService logins;
    private final GoogleLoginService googleLogins;
    private final SessionService sessions;

    LoginController(LoginService logins, GoogleLoginService googleLogins,
            SessionService sessions) {
        this.logins = logins;
        this.googleLogins = googleLogins;
        this.sessions = sessions;
    }

    /** The same answer whether or not a code was sent: nobody learns who has an account. */
    @PostMapping("/login/code")
    LoginCodeAnswer sendCode(@Valid @RequestBody LoginCodeRequest request) {
        return new LoginCodeAnswer(logins.sendCode(request.email()));
    }

    /** 200 with the token, or 401 without saying what was wrong. */
    @PostMapping("/login")
    ResponseEntity<LoginAnswer> login(@Valid @RequestBody LoginRequest request) {
        return answer(logins.login(request.requestId(), request.code()));
    }

    /** 200 with the token, or 401 alike for a false proof and an account nobody uses here. */
    @PostMapping("/login/google")
    ResponseEntity<LoginAnswer> loginWithGoogle(@Valid @RequestBody GoogleLoginRequest request) {
        return answer(googleLogins.login(request.idToken()));
    }

    private static ResponseEntity<LoginAnswer> answer(Optional<String> token) {
        return token
                .map(opened -> ResponseEntity.ok(new LoginAnswer(opened)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal SignedInTeacher teacher) {
        sessions.close(teacher.sessionId());
    }

    /** Every device of the teacher, this one too. */
    @PostMapping("/logout/everywhere")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logoutEverywhere(@AuthenticationPrincipal SignedInTeacher teacher) {
        sessions.closeAll(teacher.teacherId());
    }
}
