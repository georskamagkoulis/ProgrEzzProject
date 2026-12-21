package gr.skam.tutor.repository;

import java.time.Instant;
import java.util.Optional;

import gr.skam.tutor.entity.TeacherSession;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores the devices teachers are signed in on. */
public interface TeacherSessionRepository extends Repository<TeacherSession, Long> {

    /**
     * Saves a new session.
     *
     * @param session the session; must not be {@code null}
     * @return the saved session, with its id
     */
    TeacherSession save(TeacherSession session);

    /**
     * Finds the session of a token.
     *
     * @param tokenHash the hash of the token
     * @return the session, expired or not; empty if there is none
     */
    Optional<TeacherSession> findByTokenHash(String tokenHash);

    /**
     * Records that a session was used. An update in the database, not of the entity: if the
     * teacher signs out at the same moment there is no row, and nothing to do.
     *
     * @param id the session
     * @param now the time of use
     * @return 1, or 0 if the session is gone
     */
    @Modifying
    @Query("update TeacherSession s set s.lastUsedAt = :now where s.id = :id")
    int touch(@Param("id") Long id, @Param("now") Instant now);

    /**
     * Deletes a session; one that is gone already is no error.
     *
     * @param id the session
     * @return 1, or 0 if it was gone
     */
    @Modifying
    @Query("delete from TeacherSession s where s.id = :id")
    int deleteSession(@Param("id") Long id);

    /**
     * Deletes every session of a teacher, on every device.
     *
     * @param teacherId the teacher
     * @return how many were deleted
     */
    @Modifying
    @Query("delete from TeacherSession s where s.teacherId = :teacherId")
    int deleteAllOf(@Param("teacherId") Long teacherId);

    /**
     * Deletes the sessions of a teacher that were not used for long.
     *
     * @param teacherId the teacher
     * @param before sessions last used earlier than this go
     * @return how many were deleted
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from TeacherSession s where s.teacherId = :teacherId "
            + "and s.lastUsedAt < :before")
    int deleteUnused(@Param("teacherId") Long teacherId, @Param("before") Instant before);
}
