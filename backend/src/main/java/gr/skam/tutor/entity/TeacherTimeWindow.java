package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
 * One weekly window of a teacher's week: working hours, spare hours or blocked hours.
 *
 * <p>The hours offered to students are the {@link WindowKind#WORK} windows minus the
 * {@link WindowKind#BLOCKED} ones, on the same day.
 */
@Entity
@Table(name = "teacher_time_window")
public class TeacherTimeWindow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    private WindowKind kind;

    @Embedded
    private WeeklyInterval interval;

    /** Required by JPA, which instantiates entities through reflection. */
    protected TeacherTimeWindow() {
    }

    /**
     * Creates a window that is not yet saved.
     *
     * @param teacher the teacher whose week this is
     * @param kind what the window means
     * @param interval the weekly time it covers
     * @throws NullPointerException if any argument is {@code null}
     */
    public TeacherTimeWindow(Teacher teacher, WindowKind kind, WeeklyInterval interval) {
        this.teacher = Objects.requireNonNull(teacher, "teacher");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.interval = Objects.requireNonNull(interval, "interval");
    }

    public Long getId() {
        return id;
    }

    public WindowKind getKind() {
        return kind;
    }

    public WeeklyInterval getInterval() {
        return interval;
    }
}
