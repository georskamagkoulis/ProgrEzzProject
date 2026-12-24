package gr.skam.tutor.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** How one week differs from the timetable, as a student was last told by email, and where. */
@Entity
@Table(name = "told_week")
public class ToldWeek {

    @EmbeddedId
    private Key key;

    @Column(name = "address", nullable = false, length = 254)
    private String address;

    @Column(name = "changes", nullable = false, length = 4000)
    private String changes;

    @Column(name = "matters_until", nullable = false)
    private LocalDateTime mattersUntil;

    /** Required by JPA, which instantiates entities through reflection. */
    protected ToldWeek() {
    }

    /**
     * Records what a student is told now, at the address they have now.
     *
     * @param student the saved student
     * @param weekStart the Monday of the week
     * @param changes a text that is the same for the same changes only; empty for none
     * @param mattersUntil the start of the last lesson that this, or anything they were told
     *                     before of the same week, is about
     * @throws NullPointerException if an argument is {@code null}, or the student is not saved
     */
    public ToldWeek(Student student, LocalDate weekStart, String changes,
            LocalDateTime mattersUntil) {
        this.key = new Key(Objects.requireNonNull(student.getId(), "student id"),
                Objects.requireNonNull(weekStart, "weekStart"));
        this.address = student.getEmail();
        this.changes = Objects.requireNonNull(changes, "changes");
        this.mattersUntil = Objects.requireNonNull(mattersUntil, "mattersUntil");
    }

    /**
     * One student in one week.
     *
     * @param studentId the student
     * @param weekStart the Monday of the week
     */
    @Embeddable
    public record Key(
            @Column(name = "student_id", nullable = false) Long studentId,
            @Column(name = "week_start", nullable = false) LocalDate weekStart) {
    }

    public Key getKey() {
        return key;
    }

    public LocalDateTime getMattersUntil() {
        return mattersUntil;
    }

    /**
     * Tells whether the student knows these changes, at this address.
     *
     * @param email the address they have now
     * @param currentChanges the changes as they are now, in the form given to the constructor
     * @return {@code false} if either is another one than the last time
     */
    public boolean isStill(String email, String currentChanges) {
        return address.equals(email) && changes.equals(currentChanges);
    }
}
