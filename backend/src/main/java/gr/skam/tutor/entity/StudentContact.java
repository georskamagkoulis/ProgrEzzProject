package gr.skam.tutor.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * How the teacher knows and reaches a student: the only contact data stored (GDPR).
 *
 * @param fullName the name the teacher knows the student by
 * @param email where the lesson time is sent; unique among one teacher's students
 */
@Embeddable
public record StudentContact(
        @Column(name = "full_name", nullable = false, length = 100)
        String fullName,
        @Column(name = "email", nullable = false, length = 254)
        String email) {

    /**
     * Checks that both parts are present and normalizes the email (see
     * {@link Emails#normalize}). Format and length are checked by the service.
     *
     * @throws NullPointerException if any component is {@code null}
     */
    public StudentContact {
        Objects.requireNonNull(fullName, "fullName");
        email = Emails.normalize(email);
    }
}
