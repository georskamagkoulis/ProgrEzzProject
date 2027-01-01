package gr.skam.tutor.service;

import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;

/** Has no transaction of its own: checking a proof may wait for Google. */
@Service
class DefaultGoogleLoginService implements GoogleLoginService {

    private final GoogleTokens tokens;
    private final GoogleTeachers teachers;
    private final SessionService sessions;

    DefaultGoogleLoginService(GoogleTokens tokens, GoogleTeachers teachers,
            SessionService sessions) {
        this.tokens = tokens;
        this.teachers = teachers;
        this.sessions = sessions;
    }

    @Override
    public Optional<String> login(String idToken) {
        return tokens.read(Objects.requireNonNull(idToken, "idToken"))
                .flatMap(teachers::find)
                .map(sessions::open);
    }
}
