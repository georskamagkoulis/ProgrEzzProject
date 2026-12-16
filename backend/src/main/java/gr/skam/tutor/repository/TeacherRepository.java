package gr.skam.tutor.repository;

import java.util.Optional;

import gr.skam.tutor.entity.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;

/** Stores teachers. */
public interface TeacherRepository extends JpaRepository<Teacher, Long> {

    /**
     * Finds a teacher by email. Stored emails are normalized, so pass the address through
     * {@link gr.skam.tutor.entity.Emails#normalize} first.
     *
     * @param email the teacher's email, normalized
     * @return the teacher, or empty if no teacher has that email
     */
    Optional<Teacher> findByEmail(String email);

    /**
     * Tells whether an email is already used by a teacher.
     *
     * @param email the email in the form of {@link gr.skam.tutor.entity.Emails#normalize}
     * @return {@code true} if a teacher has it
     */
    boolean existsByEmail(String email);
}
