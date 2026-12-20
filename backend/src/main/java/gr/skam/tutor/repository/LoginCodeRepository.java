package gr.skam.tutor.repository;

import java.time.Instant;
import java.util.Optional;

import gr.skam.tutor.entity.LoginCode;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores the sign-in codes sent to teachers. */
public interface LoginCodeRepository extends Repository<LoginCode, Long> {

    /**
     * Saves a new code.
     *
     * @param code the code; must not be {@code null}
     * @return the saved code
     */
    LoginCode save(LoginCode code);

    /**
     * Finds the newest code of a teacher, the only one that can be used.
     *
     * @param teacherId the teacher
     * @return the code, expired or not; empty if there is none
     */
    Optional<LoginCode> findFirstByTeacherIdOrderByIdDesc(Long teacherId);

    /**
     * Counts the codes stored for a teacher.
     *
     * @param teacherId the teacher
     * @return how many there are, expired ones included
     */
    int countByTeacherId(Long teacherId);

    /**
     * Tells whether a code is still stored.
     *
     * @param id the code
     * @return {@code false} if it opened a session already
     */
    boolean existsById(Long id);

    /**
     * Deletes every code of a teacher, at once in the database.
     *
     * @param teacherId the teacher
     * @return how many were deleted
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from LoginCode c where c.teacherId = :teacherId")
    int deleteAllOf(@Param("teacherId") Long teacherId);

    /**
     * Deletes the old codes of a teacher, at once in the database.
     *
     * @param teacherId the teacher
     * @param before codes made earlier than this go
     * @return how many were deleted
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from LoginCode c where c.teacherId = :teacherId and c.createdAt < :before")
    int deleteOld(@Param("teacherId") Long teacherId, @Param("before") Instant before);
}
