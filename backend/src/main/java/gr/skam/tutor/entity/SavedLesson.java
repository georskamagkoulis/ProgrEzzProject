package gr.skam.tutor.entity;

import java.util.List;
import java.util.Objects;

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
 * One weekly lesson of a saved timetable: when, which subject, at whose home, and who sits in.
 *
 * <p>Created only through {@link SavedTimetable#addLesson}, so it always belongs to a timetable
 * and is saved and deleted with it. Never changed after it is saved.
 */
@Entity
@Table(name = "timetable_lesson")
public class SavedLesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "timetable_id", nullable = false)
    private SavedTimetable timetable;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;

    @Embedded
    private WeeklyInterval interval;

    @Embedded
    private LessonHome home;

    @ElementCollection
    @CollectionTable(name = "timetable_seat",
            joinColumns = @JoinColumn(name = "timetable_lesson_id"))
    @OrderBy("studentId")
    private List<SavedSeat> seats;

    // Seats at build time: erasing a student deletes their seat row, never this count.
    @Column(name = "seat_count", nullable = false, updatable = false)
    private int seatCount;

    /** Required by JPA, which instantiates entities through reflection. */
    protected SavedLesson() {
    }

    SavedLesson(SavedTimetable timetable, Long subjectId, WeeklyInterval interval,
            LessonHome home, List<SavedSeat> seats) {
        this.timetable = Objects.requireNonNull(timetable, "timetable");
        this.subjectId = Objects.requireNonNull(subjectId, "subjectId");
        this.interval = Objects.requireNonNull(interval, "interval");
        this.home = Objects.requireNonNull(home, "home");
        this.seats = List.copyOf(seats);
        this.seatCount = this.seats.size();
        if (this.seats.isEmpty()) {
            throw new IllegalArgumentException("a lesson has at least one student");
        }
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
     * @return the host student and region, as stored when the timetable was built
     */
    public LessonHome getHome() {
        return home;
    }

    /**
     * Returns the students in the lesson.
     *
     * @return the seats in student-id order, unmodifiable, never empty
     */
    public List<SavedSeat> getSeats() {
        return List.copyOf(seats);
    }

    /**
     * Returns the students still in the lesson.
     *
     * @return their ids in ascending order; fewer than at build time if a student was erased
     */
    public List<Long> getStudentIds() {
        return seats.stream()
                .map(SavedSeat::studentId)
                .sorted()
                .toList();
    }

    /**
     * Tells whether the lesson still has every student it was built with.
     *
     * @return {@code false} once a student of the lesson was erased (GDPR)
     */
    public boolean hasAllItsSeats() {
        return seats.size() == seatCount;
    }
}
