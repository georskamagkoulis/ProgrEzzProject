package gr.skam.tutor.repository;

import java.util.Optional;

import gr.skam.tutor.entity.Teacher;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * Finds a teacher and locks their row until the transaction ends ({@code SELECT ... FOR
     * UPDATE}), so that changes to the teacher's timetables run one after the other: a second
     * transaction asking for the same lock waits for the first to commit.
     *
     * @param id the teacher's id
     * @return the teacher, or empty if there is none with that id
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Teacher t where t.id = :id")
    Optional<Teacher> lockById(@Param("id") Long id);
}
