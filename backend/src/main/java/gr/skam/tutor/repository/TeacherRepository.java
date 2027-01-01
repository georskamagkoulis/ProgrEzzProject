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
     * Finds the id of a teacher by email, without loading the teacher, so that
     * {@link #lockById} reads them as they are once locked.
     *
     * @param email the email in the form of {@link gr.skam.tutor.entity.Emails#normalize}
     * @return the id, or empty if no teacher has that email
     */
    @Query("select t.id from Teacher t where t.email = :email")
    Optional<Long> findIdByEmail(@Param("email") String email);

    /**
     * Finds the id of the teacher who signs in with a Google account.
     *
     * @param googleSub the account's number at Google
     * @return the id, or empty if no teacher has signed in with it
     */
    @Query("select t.id from Teacher t where t.googleSub = :googleSub")
    Optional<Long> findIdByGoogleSub(@Param("googleSub") String googleSub);

    /**
     * Finds a teacher and locks their row until the transaction ends, so that
     * changes to the teacher's timetables run one after the other: a second
     * transaction asking for the same lock waits for the first to commit.
     *
     * @param id the teacher's id
     * @return the teacher, or empty if there is none with that id
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Teacher t where t.id = :id")
    Optional<Teacher> lockById(@Param("id") Long id);
}
