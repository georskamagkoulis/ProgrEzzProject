package gr.skam.tutor.entity;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An email to a student that the mail server has not taken yet; deleted once it has. */
@Entity
@Table(name = "outgoing_email")
public class OutgoingEmail {

    /**
     * How long to wait after each try before the next; after one more try the email is given up,
     * about nine hours after the first.
     */
    private static final List<Duration> WAITS = List.of(Duration.ofMinutes(1),
            Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2),
            Duration.ofHours(6));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false, updatable = false)
    private Long studentId;

    @Embedded
    private EmailTopic topic;

    @Column(name = "recipient", nullable = false, updatable = false, length = 254)
    private String recipient;

    @Column(name = "subject", nullable = false, updatable = false, length = 200)
    private String subject;

    @Column(name = "body", nullable = false, length = 8000)
    private String body;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "tries", nullable = false)
    private int tries;

    @Column(name = "next_try_at", nullable = false)
    private Instant nextTryAt;

    @Column(name = "given_up", nullable = false)
    private boolean givenUp;

    /** Required by JPA, which instantiates entities through reflection. */
    protected OutgoingEmail() {
    }

    /**
     * Creates an email that is not yet saved, to be sent as soon as possible.
     *
     * @param student the saved student it goes to, at the address they have now
     * @param topic what it is about
     * @param subject the subject line, up to 200 characters
     * @param body the text, up to 8000 characters
     * @param createdAt now, from the injected clock
     * @throws NullPointerException if an argument is {@code null}, or the student is not saved
     */
    public OutgoingEmail(Student student, EmailTopic topic, String subject, String body,
            Instant createdAt) {
        this.studentId = Objects.requireNonNull(student.getId(), "student id");
        this.topic = Objects.requireNonNull(topic, "topic");
        this.recipient = student.getEmail();
        this.subject = Objects.requireNonNull(subject, "subject");
        this.body = Objects.requireNonNull(body, "body");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.nextTryAt = createdAt;
    }

    /**
     * Puts off the first try.
     *
     * @param leavesAt the email is not due before this moment
     * @throws NullPointerException if {@code leavesAt} is {@code null}
     */
    public void waitUntil(Instant leavesAt) {
        nextTryAt = Objects.requireNonNull(leavesAt, "leavesAt");
    }

    /**
     * Counts one try and sets the time of the next. Call it, and commit it, before sending: if
     * the application stops halfway, the email waits like after a failure instead of being
     * lost or sent over and over. The last try also empties the text, which nobody will need
     * again; so read it before.
     *
     * @param now the time of the try
     * @return {@code false} if the email is not due and must not be sent
     */
    public boolean startTry(Instant now) {
        if (givenUp || now.isBefore(nextTryAt)) {
            return false;
        }
        if (tries < WAITS.size()) {
            nextTryAt = now.plus(WAITS.get(tries));
        } else {
            givenUp = true;
            body = "";
        }
        tries++;
        return true;
    }

    public Long getId() {
        return id;
    }

    public Long getStudentId() {
        return studentId;
    }

    public EmailTopic getTopic() {
        return topic;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Tells whether the email will not be tried again.
     *
     * @return {@code true} from the start of the last try: usually the email did not leave, but
     *         if the application stopped during that try, it may have
     */
    public boolean isGivenUp() {
        return givenUp;
    }
}
