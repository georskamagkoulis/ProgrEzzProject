package gr.skam.tutor.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.entity.OutgoingEmail;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores the emails that have not left yet. */
public interface OutgoingEmailRepository extends JpaRepository<OutgoingEmail, Long> {

    /**
     * Finds the emails whose time has come, longest waiting first.
     *
     * @param now the current time
     * @param limit how many at most
     * @return their ids
     */
    @Query("select e.id from OutgoingEmail e where e.givenUp = false and e.nextTryAt <= :now "
            + "order by e.nextTryAt, e.id")
    List<Long> findDue(@Param("now") Instant now, Limit limit);

    /**
     * Finds an email and locks its row until the transaction ends, so that two senders never
     * take the same one.
     *
     * @param id the email
     * @return the email; empty if it left, or its student was erased
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from OutgoingEmail e where e.id = :id")
    Optional<OutgoingEmail> lockById(@Param("id") Long id);

    /**
     * Tells whether an email will be tried again.
     *
     * @param id the email
     * @return {@code false} if it was given up, left, or its student was erased
     */
    boolean existsByIdAndGivenUpFalse(Long id);

    /**
     * Deletes an email, at once in the database.
     *
     * @param id the email
     * @return 0 if it is already gone, such as with its student
     */
    @Modifying
    @Query("delete from OutgoingEmail e where e.id = :id")
    int deleteIfThere(@Param("id") Long id);
}
