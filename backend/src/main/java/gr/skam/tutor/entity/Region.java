package gr.skam.tutor.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * An area of a city, such as Γαλάτσι, used instead of an address (GDPR).
 *
 * <p>Read-only reference data: the list comes from Flyway migrations, so the application
 * has no constructor for new regions.
 */
@Entity
@Table(name = "region")
public class Region {

    @Id
    private Long id;

    @Column(name = "name", nullable = false, length = 80, unique = true)
    private String name;

    /** Required by JPA, which instantiates entities through reflection. */
    protected Region() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
