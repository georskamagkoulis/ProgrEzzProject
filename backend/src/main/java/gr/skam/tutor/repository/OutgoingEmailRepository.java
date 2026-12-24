package gr.skam.tutor.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import gr.skam.tutor.dto.UnsentEmail;
import gr.skam.tutor.entity.EmailTopic;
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
     * Deletes the emails about one topic to a student, at once in the database.
     *
     * @param studentId the student
     * @param topic what they are about
     * @return how many were deleted
     */
    @Modifying
    @Query("delete from OutgoingEmail e where e.studentId = :studentId "
            + "and e.topic = :topic")
    int deleteAbout(@Param("studentId") Long studentId, @Param("topic") EmailTopic topic);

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
     * Finds the students of a teacher whose last email about a topic was given up, so it most
     * likely never arrived.
     *
     * @param teacherId the teacher
     * @param topic what the emails are about
     * @return the students' ids
     */
    @Query("select e.studentId from OutgoingEmail e, Student s where s.id = e.studentId "
            + "and s.teacher.id = :teacherId and e.topic = :topic and e.givenUp = true")
    Set<Long> findStudentsOfGivenUp(@Param("teacherId") Long teacherId,
            @Param("topic") EmailTopic topic);

    /**
     * Finds the emails to a teacher's students that failed to leave. One whose first try may
     * still be under way is not among them: that try counts from its start.
     *
     * @param teacherId the teacher
     * @param week the Monday of this week as {@code yyyy-MM-dd}; emails about earlier ones are
     *             left out
     * @return those tried more than once and those given up, oldest first
     */
    @Query("select new gr.skam.tutor.dto.UnsentEmail(s.id, s.contact.fullName, e.topic.kind, "
            + "e.topic.week, e.givenUp) from OutgoingEmail e, Student s "
            + "where s.id = e.studentId and s.teacher.id = :teacherId "
            + "and (e.givenUp = true or e.tries > 1) "
            + "and (e.topic.week = '' or e.topic.week >= :week) order by e.createdAt, e.id")
    List<UnsentEmail> findUnsent(@Param("teacherId") Long teacherId, @Param("week") String week);

    /**
     * Deletes the emails that were given up and written long ago.
     *
     * @param before only those written before this moment
     * @return how many were deleted
     */
    @Modifying
    @Query("delete from OutgoingEmail e where e.givenUp = true and e.createdAt < :before")
    int deleteGivenUp(@Param("before") Instant before);
}
