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

/**
 * A subject the teacher teaches, such as Αρχαία. Students share a group lesson only if they
 * are in the same grade and take the same subject.
 */
@Entity
@Table(name = "subject")
public class Subject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    /** Required by JPA, which instantiates entities through reflection. */
    protected Subject() {
    }

    /**
     * Creates a subject that is not yet saved.
     *
     * @param teacher the teacher who teaches it
     * @param name the subject's name, unique per teacher
     * @throws NullPointerException if any argument is {@code null}
     */
    public Subject(Teacher teacher, String name) {
        this.teacher = Objects.requireNonNull(teacher, "teacher");
        this.name = Objects.requireNonNull(name, "name");
    }

    /**
     * Tells whether this subject belongs to the given teacher.
     *
     * <p>Compares by id, so it works when one side is a lazy proxy loaded in another query;
     * reading the id of a proxy does not hit the database. Two unsaved teachers are the same
     * only if they are the same object.
     *
     * @param candidate the teacher to check
     * @return {@code true} if {@code candidate} teaches this subject
     */
    public boolean isTaughtBy(Teacher candidate) {
        Long ownerId = teacher.getId();
        if (ownerId == null) {
            // Unsaved: Teacher does not override equals, so this is "the same object".
            return teacher.equals(candidate);
        }
        return ownerId.equals(candidate.getId());
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
