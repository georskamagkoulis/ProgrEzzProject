package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A region that a teacher works in: one of the choices of their students and travel times. */
@Entity
@Table(name = "teacher_region")
public class TeacherRegion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "teacher_id", nullable = false, updatable = false)
    private Long teacherId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "region_id", nullable = false, updatable = false)
    private Region region;

    /** Required by JPA, which instantiates entities through reflection. */
    protected TeacherRegion() {
    }

    /**
     * Creates a choice that is not yet saved.
     *
     * @param teacherId the teacher
     * @param region a ready region, or one this teacher added
     * @throws NullPointerException if an argument is {@code null}
     */
    public TeacherRegion(Long teacherId, Region region) {
        this.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        this.region = Objects.requireNonNull(region, "region");
    }

    public Long getId() {
        return id;
    }

    public Region getRegion() {
        return region;
    }
}
