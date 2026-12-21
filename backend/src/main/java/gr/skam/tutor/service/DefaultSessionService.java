package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.entity.TeacherSession;
import gr.skam.tutor.repository.TeacherSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultSessionService implements SessionService {

    private static final Duration UNUSED_LIFETIME = Duration.ofDays(60);
    // Not at every request: one write a day is enough to know that a device is still used.
    private static final Duration BETWEEN_TOUCHES = Duration.ofDays(1);

    private final TeacherSessionRepository sessions;
    private final Secrets secrets;
    private final Clock clock;

    DefaultSessionService(TeacherSessionRepository sessions, Secrets secrets, Clock clock) {
        this.sessions = sessions;
        this.secrets = secrets;
        this.clock = clock;
    }

    @Override
    public String open(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Instant now = Instant.now(clock);
        sessions.deleteUnused(teacherId, now.minus(UNUSED_LIFETIME));
        String token = secrets.newToken();
        sessions.save(new TeacherSession(teacherId, secrets.hashOfToken(token), now));
        return token;
    }

    @Override
    public Optional<SignedInTeacher> find(String token) {
        Instant now = Instant.now(clock);
        Optional<TeacherSession> open = sessions.findByTokenHash(secrets.hashOfToken(token))
                .filter(session -> session.getLastUsedAt().plus(UNUSED_LIFETIME).isAfter(now));
        open.filter(session -> !session.getLastUsedAt().plus(BETWEEN_TOUCHES).isAfter(now))
                .ifPresent(session -> sessions.touch(session.getId(), now));
        return open.map(session -> new SignedInTeacher(session.getTeacherId(), session.getId()));
    }

    @Override
    public void close(Long sessionId) {
        sessions.deleteSession(Objects.requireNonNull(sessionId, "sessionId"));
    }

    @Override
    public void closeAll(Long teacherId) {
        sessions.deleteAllOf(Objects.requireNonNull(teacherId, "teacherId"));
    }
}
