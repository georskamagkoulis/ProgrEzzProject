package gr.skam.tutor.entity;

import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One device a teacher is signed in on. The device holds the token, the database its hash. */
@Entity
@Table(name = "teacher_session")
public class TeacherSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "teacher_id", nullable = false, updatable = false)
    private Long teacherId;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt;

    /** Required by JPA, which instantiates entities through reflection. */
    protected TeacherSession() {
    }

    /**
     * Creates a session that is not yet saved.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param tokenHash the hash of the token, never the token itself; must not be {@code null}
     * @param createdAt now, from the injected clock; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    public TeacherSession(Long teacherId, String tokenHash, Instant createdAt) {
        this.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.lastUsedAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getTeacherId() {
        return teacherId;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }
}
