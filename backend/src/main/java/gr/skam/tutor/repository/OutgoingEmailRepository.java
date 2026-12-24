package gr.skam.tutor.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import gr.skam.tutor.entity.EmailKind;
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

    /**
     * Deletes the emails of one kind to a student, at once in the database.
     *
     * @param studentId the student
     * @param kind what they are about
     * @return how many were deleted
     */
    @Modifying
    @Query("delete from OutgoingEmail e where e.studentId = :studentId and e.kind = :kind")
    int deleteOfKind(@Param("studentId") Long studentId, @Param("kind") EmailKind kind);

    /**
     * Deletes the emails to a student's earlier addresses, at once in the database.
     *
     * @param studentId the student
     * @param address the only address whose emails stay
     * @return how many were deleted
     */
    @Modifying
    @Query("delete from OutgoingEmail e where e.studentId = :studentId "
            + "and e.recipient <> :address")
    int deleteToOtherAddresses(@Param("studentId") Long studentId,
            @Param("address") String address);

    /**
     * Finds the students of a teacher whose last email of one kind was given up, so it most
     * likely never arrived.
     *
     * @param teacherId the teacher
     * @param kind what the emails are about
     * @return the students' ids
     */
    @Query("select e.studentId from OutgoingEmail e, Student s where s.id = e.studentId "
            + "and s.teacher.id = :teacherId and e.kind = :kind and e.givenUp = true")
    Set<Long> findStudentsOfGivenUp(@Param("teacherId") Long teacherId,
            @Param("kind") EmailKind kind);
}
