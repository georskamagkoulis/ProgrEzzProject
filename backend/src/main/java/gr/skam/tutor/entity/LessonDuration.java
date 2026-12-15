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
 * How long one of the teacher's lessons lasts for a given number of students.
 *
 * <p>For example 1 student: 60 minutes, 2 students: 90 minutes. The largest group size a
 * teacher defines is the largest group the engine may form.
 */
@Entity
@Table(name = "lesson_duration")
public class LessonDuration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @Column(name = "group_size", nullable = false)
    private int groupSize;

    @Column(name = "minutes", nullable = false)
    private int minutes;

    /** Required by JPA, which instantiates entities through reflection. */
    protected LessonDuration() {
    }

    /**
     * Creates a duration rule that is not yet saved. Ranges are checked by the service and by
     * the database (1-6 students, 15-240 minutes in 15-minute steps).
     *
     * @param teacher the teacher the rule belongs to
     * @param groupSize the number of students in the lesson
     * @param minutes the length of the lesson in minutes
     * @throws NullPointerException if {@code teacher} is {@code null}
     */
    public LessonDuration(Teacher teacher, int groupSize, int minutes) {
        this.teacher = Objects.requireNonNull(teacher, "teacher");
        this.groupSize = groupSize;
        this.minutes = minutes;
    }

    public Long getId() {
        return id;
    }

    public int getGroupSize() {
        return groupSize;
    }

    public int getMinutes() {
        return minutes;
    }
}
