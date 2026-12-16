package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Which saved timetable a teacher uses for the year: at most one per teacher, since the
 * teacher's id is the key.
 *
 * <p>The database also checks that the timetable is the teacher's own: its foreign key covers
 * both the timetable and the teacher.
 */
@Entity
@Table(name = "active_timetable")
public class ActiveTimetable {

    @Id
    @Column(name = "teacher_id")
    private Long teacherId;

    @Column(name = "timetable_id", nullable = false)
    private Long timetableId;

    /** Required by JPA, which instantiates entities through reflection. */
    protected ActiveTimetable() {
    }

    /**
     * Makes a timetable the teacher's active one.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param timetableId one of the teacher's saved timetables; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    public ActiveTimetable(Long teacherId, Long timetableId) {
        this.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        this.timetableId = Objects.requireNonNull(timetableId, "timetableId");
    }

    public Long getTimetableId() {
        return timetableId;
    }

    /**
     * Switches the teacher to another of their saved timetables.
     *
     * @param otherTimetableId the timetable to use from now on; must not be {@code null}
     * @throws NullPointerException if {@code otherTimetableId} is {@code null}
     */
    public void switchTo(Long otherTimetableId) {
        this.timetableId = Objects.requireNonNull(otherTimetableId, "otherTimetableId");
    }
}
