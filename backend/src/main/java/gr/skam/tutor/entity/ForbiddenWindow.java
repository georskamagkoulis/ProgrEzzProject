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
 * A time the teacher forbade to a student for a subject: no lesson of that subject with the
 * student overlaps it, in any build, until the teacher allows it again.
 *
 * <p>Never changed after it is saved.
 */
@Entity
@Table(name = "forbidden_window")
public class ForbiddenWindow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false, updatable = false)
    private Teacher teacher;

    @Column(name = "student_id", nullable = false, updatable = false)
    private Long studentId;

    @Column(name = "subject_id", nullable = false, updatable = false)
    private Long subjectId;

    @Embedded
    private WeeklyInterval interval;

    /** Required by JPA, which instantiates entities through reflection. */
    protected ForbiddenWindow() {
    }

    /**
     * Creates a forbidden time that is not yet saved.
     *
     * @param teacher the teacher who forbids it; must not be {@code null}
     * @param studentId the student; must not be {@code null}
     * @param subjectId the subject; must not be {@code null}
     * @param interval the forbidden time each week; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    public ForbiddenWindow(Teacher teacher, Long studentId, Long subjectId,
            WeeklyInterval interval) {
        this.teacher = Objects.requireNonNull(teacher, "teacher");
        this.studentId = Objects.requireNonNull(studentId, "studentId");
        this.subjectId = Objects.requireNonNull(subjectId, "subjectId");
        this.interval = Objects.requireNonNull(interval, "interval");
    }

    /**
     * Tells whether this forbids a lesson to one of its students: the same subject, an
     * overlapping time and a student of the lesson.
     *
     * @param lesson a lesson of a saved timetable
     * @return {@code true} if a lock of the lesson could not hold with this forbidden time
     */
    public boolean forbids(SavedLesson lesson) {
        return subjectId.equals(lesson.getSubjectId()) && interval.overlaps(lesson.getInterval())
                && lesson.getStudentIds().contains(studentId);
    }

    /**
     * Tells whether this already forbids the time of a lesson to one student.
     *
     * @param otherStudentId the student
     * @param lesson a lesson of a saved timetable
     * @return {@code true} for the same student, subject and exactly the same time
     */
    public boolean isSameAs(Long otherStudentId, SavedLesson lesson) {
        return studentId.equals(otherStudentId) && subjectId.equals(lesson.getSubjectId())
                && interval.equals(lesson.getInterval());
    }

    public Long getId() {
        return id;
    }

    public Long getStudentId() {
        return studentId;
    }

    public Long getSubjectId() {
        return subjectId;
    }

    public WeeklyInterval getInterval() {
        return interval;
    }
}
