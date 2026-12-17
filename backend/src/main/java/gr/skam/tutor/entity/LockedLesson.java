package gr.skam.tutor.entity;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * A lesson the teacher locked: every build keeps it exactly so, at the same home, until the
 * teacher unlocks it.
 *
 * <p>A copy of a lesson of a timetable, not a link to it, so it outlives the drafts it was
 * taken from. Never changed after it is saved: to change a lock, delete it and lock again.
 */
@Entity
@Table(name = "locked_lesson")
public class LockedLesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false, updatable = false)
    private Teacher teacher;

    @Column(name = "subject_id", nullable = false, updatable = false)
    private Long subjectId;

    @Embedded
    private WeeklyInterval interval;

    @Embedded
    private LessonHome home;

    @ElementCollection
    @CollectionTable(name = "locked_seat", joinColumns = @JoinColumn(name = "locked_lesson_id"))
    @Column(name = "student_id", nullable = false)
    @OrderBy
    private List<Long> studentIds;

    /** Required by JPA, which instantiates entities through reflection. */
    protected LockedLesson() {
    }

    /**
     * Creates a lock that is not yet saved.
     *
     * @param teacher the teacher who locks it; must not be {@code null}
     * @param subjectId the subject; must not be {@code null}
     * @param interval when it takes place each week; must not be {@code null}
     * @param home the host student and region; must not be {@code null}
     * @param studentIds the students in it, in any order, the host among them
     * @throws NullPointerException if an argument or a student id is {@code null}
     * @throws IllegalArgumentException if a student is listed twice, or the host is not one
     *         of the students
     */
    public LockedLesson(Teacher teacher, Long subjectId, WeeklyInterval interval,
            LessonHome home, List<Long> studentIds) {
        this.teacher = Objects.requireNonNull(teacher, "teacher");
        this.subjectId = Objects.requireNonNull(subjectId, "subjectId");
        this.interval = Objects.requireNonNull(interval, "interval");
        this.home = Objects.requireNonNull(home, "home");
        // Sorted here, as @OrderBy sorts them when loaded: the same order before and after.
        this.studentIds = studentIds.stream().sorted().toList();
        if (this.studentIds.stream().distinct().count() != this.studentIds.size()) {
            throw new IllegalArgumentException("a student listed twice: " + this.studentIds);
        }
        if (!this.studentIds.contains(home.hostStudentId())) {
            throw new IllegalArgumentException("the host " + home.hostStudentId()
                    + " is not one of the students " + this.studentIds);
        }
    }

    /**
     * Creates a lock that keeps a lesson of a saved timetable exactly as it is.
     *
     * @param teacher the teacher who locks it; must not be {@code null}
     * @param lesson the lesson to copy; its students are copied as they are now
     * @return the lock, not yet saved
     * @throws IllegalArgumentException if the host of the lesson is no longer in it
     */
    public static LockedLesson copyOf(Teacher teacher, SavedLesson lesson) {
        return new LockedLesson(teacher, lesson.getSubjectId(), lesson.getInterval(),
                lesson.getHome(), lesson.getStudentIds());
    }

    /**
     * Tells whether this lock keeps exactly this lesson: the same subject, time, home and
     * students.
     *
     * @param lesson a lesson of a saved timetable
     * @return {@code true} if locking the lesson again would add nothing
     */
    public boolean isCopyOf(SavedLesson lesson) {
        return subjectId.equals(lesson.getSubjectId()) && interval.equals(lesson.getInterval())
                && home.equals(lesson.getHome())
                // As sets: the students have no order, and the list Hibernate loads (a bag)
                // compares by identity, not by content.
                && Set.copyOf(studentIds).equals(Set.copyOf(lesson.getStudentIds()));
    }

    /**
     * Tells whether forbidding this lesson to its students would break this lock: the same
     * subject, an overlapping time and a student in common.
     *
     * @param lesson a lesson of a saved timetable
     * @return {@code true} if this lock cannot hold once the lesson is forbidden
     */
    public boolean clashesWith(SavedLesson lesson) {
        return subjectId.equals(lesson.getSubjectId()) && interval.overlaps(lesson.getInterval())
                && lesson.getStudentIds().stream().anyMatch(studentIds::contains);
    }

    /**
     * Tells whether a student is in the lesson.
     *
     * @param studentId the student
     * @return {@code true} if the student is one of the locked students, host or not
     */
    public boolean includes(Long studentId) {
        return studentIds.contains(studentId);
    }

    public Long getId() {
        return id;
    }

    public Long getSubjectId() {
        return subjectId;
    }

    public WeeklyInterval getInterval() {
        return interval;
    }

    /**
     * Returns where the lesson takes place.
     *
     * @return the host student and region, as they were when it was locked
     */
    public LessonHome getHome() {
        return home;
    }

    /**
     * Returns the students in the lesson.
     *
     * @return their ids in ascending order, unmodifiable, never empty
     */
    public List<Long> getStudentIds() {
        return List.copyOf(studentIds);
    }
}
