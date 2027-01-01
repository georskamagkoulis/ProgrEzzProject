package gr.skam.tutor.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * A weekly timetable the engine built for a teacher, kept as it was built.
 *
 * <p>A draft until the teacher makes it active ({@link ActiveTimetable}). Lessons are kept in
 * the order they were added, the week order the engine gives. Students, subjects and regions
 * are kept by id: the names are read when the timetable is shown.
 */
@Entity
@Table(name = "timetable")
public class SavedTimetable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @Embedded
    private BuildStamp stamp;

    @Column(name = "proven_best", nullable = false)
    private boolean provenBest;

    @Embedded
    private SavedScore score;

    // Lessons at build time: a cascade deletes lesson rows, never this count.
    @Column(name = "lesson_count", nullable = false, updatable = false)
    private int lessonCount;

    // The id of the best timetable of this one's build, for an alternative; null for a best one.
    @Column(name = "alternative_of", updatable = false)
    private Long alternativeOf;

    // Identity ids grow in insertion order, so ordering by id keeps the engine's week order.
    @OneToMany(mappedBy = "timetable", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<SavedLesson> lessons;

    @ElementCollection
    @CollectionTable(name = "timetable_gap", joinColumns = @JoinColumn(name = "timetable_id"))
    @OrderBy("studentId, subjectId")
    private List<SavedGap> gaps;

    /** Required by JPA, which instantiates entities through reflection. */
    protected SavedTimetable() {
    }

    /**
     * Starts an empty timetable of a build, its best or an alternative; add its lessons and
     * gaps before saving it.
     *
     * @param teacher the teacher; must not be {@code null}
     * @param stamp when it was built, and under which adjustments; must not be {@code null}
     * @param provenBest whether the solver proved it the best of its kind
     * @param score its costs; must not be {@code null}
     * @param alternativeOf the id of the best timetable of its build; {@code null} for a best
     *                      timetable
     * @throws NullPointerException if a required argument is {@code null}
     */
    public SavedTimetable(Teacher teacher, BuildStamp stamp, boolean provenBest,
            SavedScore score, Long alternativeOf) {
        this.alternativeOf = alternativeOf;
        this.teacher = Objects.requireNonNull(teacher, "teacher");
        this.stamp = Objects.requireNonNull(stamp, "stamp");
        this.provenBest = provenBest;
        this.score = Objects.requireNonNull(score, "score");
        // Only here: for a timetable loaded from the database, Hibernate sets both lists.
        this.lessons = new ArrayList<>();
        this.gaps = new ArrayList<>();
    }

    /**
     * Adds a lesson after the ones added before.
     *
     * @param subjectId the subject; must not be {@code null}
     * @param interval when it takes place each week; must not be {@code null}
     * @param home the student at whose home it takes place, and the region; must not be
     *             {@code null}
     * @param seats the students in it, at least one
     * @throws NullPointerException if an argument or a seat is {@code null}
     * @throws IllegalArgumentException if there are no seats
     */
    public void addLesson(Long subjectId, WeeklyInterval interval, LessonHome home,
            List<SavedSeat> seats) {
        lessons.add(new SavedLesson(this, subjectId, interval, home, seats));
        lessonCount++;
    }

    /**
     * Records lessons of a student's subject that the timetable leaves out.
     *
     * @param gap the student, subject and number of missing lessons; must not be {@code null}
     * @throws NullPointerException if {@code gap} is {@code null}
     */
    public void addGap(SavedGap gap) {
        gaps.add(Objects.requireNonNull(gap, "gap"));
    }

    public Long getId() {
        return id;
    }

    /**
     * Returns which of the teacher's adjustments the timetable was built under.
     *
     * @return the teacher's adjustments version at the build
     */
    public int getAdjustmentsVersion() {
        return stamp.adjustmentsVersion();
    }

    /**
     * Tells whether the teacher's locks, forbidden times or wishes changed after the timetable was
     * built. A change taken back counts too: only the number of changes is kept.
     *
     * @return {@code true} if it was built under older adjustments
     */
    public boolean adjustmentsChangedSince() {
        return stamp.adjustmentsVersion() != teacher.getAdjustmentsVersion();
    }

    /**
     * Tells whether the teacher's wishes changed after the timetable was built. A change taken
     * back counts too.
     *
     * @return {@code true} if it was built with other wishes
     */
    public boolean wishesChangedSince() {
        return teacher.wishesChangedAfter(stamp.adjustmentsVersion());
    }

    /**
     * Returns which of the students' answers the timetable was built with.
     *
     * @return the teacher's answers version at the build
     */
    public int getAnswersVersion() {
        return stamp.answersVersion();
    }

    public boolean isProvenBest() {
        return provenBest;
    }

    /**
     * Tells whether the database deleted part of the timetable after it was built: erasing a
     * student deletes their seats and the lessons at their home, deleting a subject its
     * lessons. Such a timetable no longer shows a real week; the teacher should build again.
     *
     * @return {@code true} if a lesson, or a student of a lesson, is missing
     */
    public boolean needsRebuild() {
        return lessons.size() != lessonCount
                || lessons.stream().anyMatch(lesson -> !lesson.hasAllItsSeats());
    }

    public SavedScore getScore() {
        return score;
    }

    /**
     * Returns the lessons in week order.
     *
     * @return an unmodifiable copy
     */
    public List<SavedLesson> getLessons() {
        return List.copyOf(lessons);
    }

    /**
     * Returns the subjects that are not fully placed, by student then subject id.
     *
     * @return an unmodifiable copy
     */
    public List<SavedGap> getGaps() {
        return List.copyOf(gaps);
    }
}
