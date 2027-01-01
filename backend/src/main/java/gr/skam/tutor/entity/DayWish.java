package gr.skam.tutor.entity;

import java.time.DayOfWeek;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The most lessons a teacher would like to have on a day; one for each day. */
@Entity
@Table(name = "day_wish")
public class DayWish {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "teacher_id", nullable = false, updatable = false)
    private Long teacherId;

    @Column(name = "day_of_week", nullable = false, updatable = false)
    @Convert(converter = DayOfWeekConverter.class)
    private DayOfWeek day;

    @Column(name = "at_most", nullable = false, updatable = false)
    private int atMost;

    /** Required by JPA, which instantiates entities through reflection. */
    protected DayWish() {
    }

    /**
     * Creates a wish that is not yet saved.
     *
     * @param teacherId the teacher
     * @param day the day
     * @param atMost the most lessons, a group being one; 0 for a day off
     * @throws NullPointerException if a reference argument is {@code null}
     * @throws IllegalArgumentException if {@code atMost} is negative
     */
    public DayWish(Long teacherId, DayOfWeek day, int atMost) {
        this.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        this.day = Objects.requireNonNull(day, "day");
        if (atMost < 0) {
            throw new IllegalArgumentException("negative number of lessons: " + atMost);
        }
        this.atMost = atMost;
    }

    public Long getId() {
        return id;
    }

    public DayOfWeek getDay() {
        return day;
    }

    public int getAtMost() {
        return atMost;
    }
}
