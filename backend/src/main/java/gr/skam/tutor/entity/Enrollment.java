package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A student taking one subject: how many lessons a week, and alone or in a group.
 *
 * <p>Created only through {@link Student#enrollIn}, so it always belongs to a student and is
 * saved and deleted with that student.
 */
@Entity
@Table(name = "enrollment")
public class Enrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @Column(name = "lessons_per_week", nullable = false)
    private int lessonsPerWeek;

    @Enumerated(EnumType.STRING)
    @Column(name = "group_preference", nullable = false, length = 6)
    private GroupPreference groupPreference;

    /** Required by JPA, which instantiates entities through reflection. */
    protected Enrollment() {
    }

    Enrollment(Student student, Subject subject, int lessonsPerWeek,
            GroupPreference groupPreference) {
        this.student = Objects.requireNonNull(student, "student");
        this.subject = Objects.requireNonNull(subject, "subject");
        this.lessonsPerWeek = lessonsPerWeek;
        this.groupPreference = Objects.requireNonNull(groupPreference, "groupPreference");
    }

    public Long getId() {
        return id;
    }

    public Subject getSubject() {
        return subject;
    }

    /**
     * Returns the id of the subject taken.
     *
     * @return the subject id; reading it does not load a lazy subject
     */
    public Long getSubjectId() {
        return subject.getId();
    }

    public int getLessonsPerWeek() {
        return lessonsPerWeek;
    }

    public GroupPreference getGroupPreference() {
        return groupPreference;
    }
}
