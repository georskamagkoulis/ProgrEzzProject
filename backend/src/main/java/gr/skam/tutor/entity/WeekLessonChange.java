package gr.skam.tutor.entity;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * How one lesson of a timetable differs in one week: at another time, or not at all.
 *
 * <p>Never changed after it is saved: a new change of the same week replaces it.
 */
@Entity
@Table(name = "week_lesson_change")
public class WeekLessonChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "timetable_lesson_id", nullable = false, updatable = false)
    private Long lessonId;

    @Column(name = "week_start", nullable = false, updatable = false)
    private LocalDate weekStart;

    @Column(name = "cancellations", nullable = false, updatable = false)
    private int cancellations;

    // Hibernate reads three null columns as a null interval: the lesson does not take place.
    @Embedded
    @AttributeOverride(name = "day", column = @Column(name = "day_of_week"))
    @AttributeOverride(name = "start", column = @Column(name = "start_time"))
    @AttributeOverride(name = "end", column = @Column(name = "end_time"))
    private WeeklyInterval interval;

    /** Required by JPA, which instantiates entities through reflection. */
    protected WeekLessonChange() {
    }

    /**
     * Creates a change that is not yet saved.
     *
     * @param lessonId the lesson of the saved timetable; must not be {@code null}
     * @param weekStart the Monday of the week; must not be {@code null}
     * @param cancellations how often the lesson was cancelled this week; 0 if it only moved
     * @param interval when it takes place this week; {@code null} if it does not
     * @throws NullPointerException if {@code lessonId} or {@code weekStart} is {@code null}
     * @throws IllegalArgumentException if {@code cancellations} is negative, or the lesson
     *         does not take place without having been cancelled
     */
    public WeekLessonChange(Long lessonId, LocalDate weekStart, int cancellations,
            WeeklyInterval interval) {
        this.lessonId = Objects.requireNonNull(lessonId, "lessonId");
        this.weekStart = Objects.requireNonNull(weekStart, "weekStart");
        if (cancellations < 0 || (interval == null && cancellations == 0)) {
            throw new IllegalArgumentException("cancellations: " + cancellations);
        }
        this.cancellations = cancellations;
        this.interval = interval;
    }

    public Long getId() {
        return id;
    }

    public Long getLessonId() {
        return lessonId;
    }

    public LocalDate getWeekStart() {
        return weekStart;
    }

    public int getCancellations() {
        return cancellations;
    }

    /**
     * Returns when the lesson takes place this week.
     *
     * @return the time, or empty if the lesson does not take place
     */
    public Optional<WeeklyInterval> getInterval() {
        return Optional.ofNullable(interval);
    }
}
