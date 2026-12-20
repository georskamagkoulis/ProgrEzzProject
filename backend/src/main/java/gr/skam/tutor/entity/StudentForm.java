package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The link of one teacher's student form: at most one, since the teacher's id is the key. */
@Entity
@Table(name = "student_form")
public class StudentForm {

    @Id
    @Column(name = "teacher_id")
    private Long teacherId;

    @Column(name = "token", nullable = false, length = 64)
    private String token;

    @Column(name = "is_open", nullable = false)
    private boolean open;

    /** Required by JPA, which instantiates entities through reflection. */
    protected StudentForm() {
    }

    /**
     * Creates a closed form that is not yet saved.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param token the secret part of the link; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    public StudentForm(Long teacherId, String token) {
        this.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        this.token = Objects.requireNonNull(token, "token");
    }

    public String getToken() {
        return token;
    }

    public boolean isOpen() {
        return open;
    }

    /**
     * Opens or closes the form; the link stays the same.
     *
     * @param accepting whether students can fill it in
     */
    public void accept(boolean accepting) {
        this.open = accepting;
    }

    /**
     * Replaces the link; the old one stops working at once.
     *
     * @param newToken the secret part of the new link; must not be {@code null}
     * @throws NullPointerException if {@code newToken} is {@code null}
     */
    public void renew(String newToken) {
        this.token = Objects.requireNonNull(newToken, "newToken");
    }
}
