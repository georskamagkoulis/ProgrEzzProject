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

    /** Records that the teacher no longer works at a tutoring school. */
    public void leaveSchool() {
        placeSchool(Optional.empty());
    }

    /** The only place that maps "no school" to the nullable column's null. */
    private void placeSchool(Optional<Region> region) {
        this.schoolRegion = region.orElse(null);
    }
}
