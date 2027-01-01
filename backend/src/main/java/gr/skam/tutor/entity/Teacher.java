package gr.skam.tutor.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A private tutor who uses the app. Owns every other record except regions.
 *
 * <p>Holds no collections: students, windows and the rest are read through repositories
 * filtered by teacher, so loading a teacher never pulls in a whole school year of data.
 */
@Entity
@Table(name = "teacher")
public class Teacher {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Column(name = "email", nullable = false, length = 254, unique = true)
    private String email;

    // Null for a teacher without a tutoring school.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_region_id")
    private Region schoolRegion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    // Counts the changes of the teacher's locked lessons, forbidden times and wishes; see
    // V7 and V17.
    @Column(name = "adjustments_version", nullable = false)
    private int adjustmentsVersion;

    // The adjustments version at the last change of the teacher's wishes; see V17.
    @Column(name = "wishes_version", nullable = false)
    private int wishesVersion;

    // Counts the changes students made to their answers; see V11.
    @Column(name = "answers_version", nullable = false)
    private int answersVersion;

    // The Google account the teacher signs in with; null until the first time. See V19.
    @Column(name = "google_sub", length = 255, unique = true)
    private String googleSub;

    /** Required by JPA, which instantiates entities through reflection. */
    protected Teacher() {
    }

    /**
     * Creates a teacher that is not yet saved.
     *
     * @param displayName the name shown to the teacher's students
     * @param email the teacher's login and contact address, unique among teachers; stored
     *              in the form of {@link Emails#normalize}
     * @param createdAt when the account was created, from the injected clock
     * @throws NullPointerException if any argument is {@code null}
     */
    public Teacher(String displayName, String email, Instant createdAt) {
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.email = Emails.normalize(email);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public Long getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getEmail() {
        return email;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Links the Google account the teacher signs in with from now on, unless one is linked
     * already. Only for an account with the teacher's own email, and with the teacher's row
     * locked.
     *
     * @param sub the account's number at Google; must not be {@code null}
     * @return whether the linked account is this one; {@code false} if it is another
     * @throws NullPointerException if {@code sub} is {@code null}
     */
    public boolean linkGoogle(String sub) {
        Objects.requireNonNull(sub, "sub");
        if (googleSub == null) {
            googleSub = sub;
        }
        return googleSub.equals(sub);
    }

    /**
     * Returns the region of the tutoring school.
     *
     * @return the region; empty for a teacher without a tutoring school
     */
    public Optional<Region> getSchoolRegion() {
        return Optional.ofNullable(schoolRegion);
    }

    /**
     * Records that the teacher's tutoring school is in a region.
     *
     * @param region the school's region; must not be {@code null}
     * @throws NullPointerException if {@code region} is {@code null}
     */
    public void moveSchoolTo(Region region) {
        placeSchool(Optional.of(region));
    }

    /**
     * Returns how many times the teacher's locked lessons, forbidden times and wishes have
     * changed.
     *
     * @return 0 for a teacher who never changed them
     */
    public int getAdjustmentsVersion() {
        return adjustmentsVersion;
    }

    /**
     * Records a change of the teacher's locked lessons or forbidden times.
     *
     * <p>Call it in the same transaction as the change itself, so no reader ever sees the new
     * adjustments with the old version (a build would be stamped as made without them), and
     * with the teacher's row locked ({@code TeacherRepository#lockById}), so two changes at
     * once never count as one.
     *
     * <p>Rows the database deletes by cascade need no call: a lock deleted with a student or
     * subject was in the best timetable of every build, which then lost that lesson too and is
     * refused as needing a rebuild; a forbidden time of a student or subject that is gone
     * forbids nothing. A new cascade that does neither must count a change.
     */
    public void adjustmentsChanged() {
        adjustmentsVersion++;
    }

    /**
     * Records a change of the teacher's wishes, which is a change of the adjustments too: both
     * hold only in the next build. Call it as {@link #adjustmentsChanged}.
     */
    public void wishesChanged() {
        adjustmentsChanged();
        wishesVersion = adjustmentsVersion;
    }

    /**
     * Tells whether the teacher's wishes changed after some adjustments version.
     *
     * @param version the {@link #getAdjustmentsVersion()} something was built with
     * @return {@code true} if it was built with other wishes; a change taken back counts too
     */
    public boolean wishesChangedAfter(int version) {
        return wishesVersion > version;
    }

    /**
     * Returns how many times the teacher's students have changed their answers.
     *
     * @return 0 if none ever did
     */
    public int getAnswersVersion() {
        return answersVersion;
    }

    /**
     * Records that a student changed their answer. The teacher's row must be locked, as for
     * {@link #adjustmentsChanged}.
     *
     * @return the new version, for the student to keep
     */
    public int answerChanged() {
        answersVersion++;
        return answersVersion;
    }

    /** Records that the teacher no longer works at a tutoring school. */
    public void leaveSchool() {
        placeSchool(Optional.empty());
    }

    /** The only place that maps "no school" to the nullable column's null. */
    private void placeSchool(Optional<Region> region) {
        this.schoolRegion = region.orElse(null);
    }
}
