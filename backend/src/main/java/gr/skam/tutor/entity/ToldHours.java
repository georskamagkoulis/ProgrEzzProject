package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The weekly hours a student was last told by email, and at which address. */
@Entity
@Table(name = "told_hours")
public class ToldHours {

    @Id
    @Column(name = "student_id")
    private Long studentId;

    @Column(name = "address", nullable = false, length = 254)
    private String address;

    @Column(name = "hours", nullable = false, length = 2000)
    private String hours;

    /** Required by JPA, which instantiates entities through reflection. */
    protected ToldHours() {
    }

    /**
     * Records what a student is told now, at the address they have now.
     *
     * @param student the saved student
     * @param hours a text that is the same for the same lessons only; empty for no lessons
     * @throws NullPointerException if {@code hours} is {@code null}, or the student is not saved
     */
    public ToldHours(Student student, String hours) {
        this.studentId = Objects.requireNonNull(student.getId(), "student id");
        this.address = student.getEmail();
        this.hours = Objects.requireNonNull(hours, "hours");
    }

    public Long getStudentId() {
        return studentId;
    }

    /**
     * Tells whether the student knows these hours, at this address.
     *
     * @param email the address they have now
     * @param currentHours the hours they have now, in the form given to the constructor
     * @return {@code false} if either is another one than the last time
     */
    public boolean isStill(String email, String currentHours) {
        return address.equals(email) && hours.equals(currentHours);
    }
}
