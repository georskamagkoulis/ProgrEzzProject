package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.entity.LoginCode;
import org.springframework.stereotype.Service;

/**
 * Has no transaction of its own: hashing a code is slow on purpose, and must not keep a
 * database connection or the lock of a teacher's row while it runs. Each step of
 * {@link LoginCodes} is a short transaction.
 */
@Service
class DefaultLoginService implements LoginService {

    private final LoginCodes codes;
    private final SessionService sessions;
    private final Secrets secrets;
    private final Clock clock;

    DefaultLoginService(LoginCodes codes, SessionService sessions, Secrets secrets,
            Clock clock) {
        this.codes = codes;
        this.sessions = sessions;
        this.secrets = secrets;
        this.clock = clock;
    }

    @Override
    public void sendCode(String email) {
        String address = Emails.normalize(email);
        String code = secrets.newCode();
        // Hashed whether or not the address has an account, so the time does not show it.
        String hash = secrets.hashOfCode(code);
        codes.issue(new LoginCodeIssued(address, code), hash, Instant.now(clock));
    }

    /** The try is counted and committed before the code is compared. */
    @Override
    public Optional<String> login(String email, String code) {
        Objects.requireNonNull(code, "code");
        Optional<LoginCode> usable =
                codes.takeTry(Emails.normalize(email), Instant.now(clock));
        if (usable.isEmpty()) {
            secrets.pretendToMatch(code);
            return Optional.empty();
        }
        return usable
                .filter(stored -> secrets.matches(code, stored.getCodeHash()))
                .filter(codes::redeem)
                .map(stored -> sessions.open(stored.getTeacherId()));
    }
}
