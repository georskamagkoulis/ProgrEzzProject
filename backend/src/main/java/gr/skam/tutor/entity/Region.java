package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * An area of a city, such as Γαλάτσι, used instead of an address (GDPR).
 *
 * <p>Either ready, from a Flyway migration and shared by every teacher, or added by one
 * teacher, who alone sees it.
 */
@Entity
@Table(name = "region")
public class Region {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Null for a ready region.
    @Column(name = "teacher_id", updatable = false)
    private Long teacherId;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    /** Required by JPA, which instantiates entities through reflection. */
    protected Region() {
    }

    /**
     * Creates a teacher's own region, not yet saved.
     *
     * @param teacherId the teacher who adds it
     * @param name the region's name, unique per teacher
     * @throws NullPointerException if an argument is {@code null}
     */
    public Region(Long teacherId, String name) {
        this.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        this.name = Objects.requireNonNull(name, "name");
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    /**
     * Tells whether a teacher added this region, instead of finding it ready.
     *
     * @return {@code true} if it belongs to one teacher, who may rename it
     */
    public boolean isAddedByTeacher() {
        return teacherId != null;
    }

    /**
     * Corrects the name of a region a teacher added.
     *
     * @param newName the new name; must not be {@code null}
     * @throws NullPointerException if {@code newName} is {@code null}
     * @throws IllegalStateException if the region is a ready one, which every teacher shares
     */
    public void rename(String newName) {
        if (!isAddedByTeacher()) {
            throw new IllegalStateException("Ready region " + id + " cannot be renamed");
        }
        this.name = Objects.requireNonNull(newName, "newName");
    }
}
