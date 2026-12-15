package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One of a student's alternative weekly time windows, with its rank: 1 is the first choice.
 *
 * <p>Created only through {@link Student#prefer}, so it always belongs to a student and is
 * saved and deleted with that student.
 */
@Entity
@Table(name = "time_preference")
public class TimePreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "priority", nullable = false)
    private int priority;

    @Embedded
    private WeeklyInterval interval;

    /** Required by JPA, which instantiates entities through reflection. */
    protected TimePreference() {
    }

    TimePreference(Student student, int priority, WeeklyInterval interval) {
        this.student = Objects.requireNonNull(student, "student");
        this.priority = priority;
        this.interval = Objects.requireNonNull(interval, "interval");
    }

    public Long getId() {
        return id;
    }

    public int getPriority() {
        return priority;
    }

    public WeeklyInterval getInterval() {
        return interval;
    }
}
