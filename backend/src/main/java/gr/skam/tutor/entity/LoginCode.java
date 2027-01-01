package gr.skam.tutor.entity;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A one-time code sent to a teacher to sign in, for the request that asked for it. Both the
 * code and the secret of the request are kept only as hashes.
 */
@Entity
@Table(name = "login_code")
public class LoginCode {

    /** How long a code can be used after it was made. */
    public static final Duration LIFETIME = Duration.ofMinutes(10);

    /** How many times a code can be tried. */
    public static final int MAX_ATTEMPTS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "teacher_id", nullable = false, updatable = false)
    private Long teacherId;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "code_hash", nullable = false, updatable = false, length = 100)
    private String codeHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "attempts_left", nullable = false)
    private int attemptsLeft;

    /** Required by JPA, which instantiates entities through reflection. */
    protected LoginCode() {
    }

    /**
     * Creates a code that is not yet saved.
     *
     * @param teacherId the teacher it is sent to; must not be {@code null}
     * @param requestHash the hash of the secret given to whoever asked; must not be {@code null}
     * @param codeHash the hash of the code, never the code itself; must not be {@code null}
     * @param createdAt now, from the injected clock; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    public LoginCode(Long teacherId, String requestHash, String codeHash, Instant createdAt) {
        this.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        this.requestHash = Objects.requireNonNull(requestHash, "requestHash");
        this.codeHash = Objects.requireNonNull(codeHash, "codeHash");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.expiresAt = createdAt.plus(LIFETIME);
        this.attemptsLeft = MAX_ATTEMPTS;
    }

    public Long getId() {
        return id;
    }

    public Long getTeacherId() {
        return teacherId;
    }

    public String getCodeHash() {
        return codeHash;
    }

    /**
     * Counts one try of the code. Call it, and commit it, before comparing.
     *
     * @param now the time of the try
     * @return {@code false} if the code has no tries left or has expired and must not be compared
     */
    public boolean tryAt(Instant now) {
        if (attemptsLeft == 0 || !now.isBefore(expiresAt)) {
            return false;
        }
        attemptsLeft--;
        return true;
    }
}
