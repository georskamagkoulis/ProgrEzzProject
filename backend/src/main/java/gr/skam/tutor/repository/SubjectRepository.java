package gr.skam.tutor.repository;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.entity.Subject;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores the subjects of teachers. */
public interface SubjectRepository extends JpaRepository<Subject, Long> {

    /**
     * Finds one of a teacher's subjects. Empty for another teacher's subject, so an id taken
     * from someone else's data cannot be used.
     *
     * @param id the subject's id
     * @param teacherId the id of the teacher who must own it
     * @return the subject, or empty if it does not exist or belongs to another teacher
     */
    Optional<Subject> findByIdAndTeacherId(Long id, Long teacherId);

    /**
     * Finds one of a teacher's subjects and locks its row until the transaction ends, before
     * the subject is deleted.
     *
     * <p>Saving an enrollment makes the database check the subject row (in PostgreSQL with a
     * {@code FOR KEY SHARE} lock), which waits for this lock. So a student cannot be enrolled
     * between counting the subject's students and deleting it: the enrollment either commits
     * first and is counted, or waits and then fails because the subject is gone. Without the
     * lock, {@code on delete cascade} would silently remove that new enrollment.
     *
     * @param id the subject's id
     * @param teacherId the id of the teacher who must own it
     * @return the locked subject, or empty if it does not exist or belongs to another teacher
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Subject s where s.id = :id and s.teacher.id = :teacherId")
    Optional<Subject> findForDeletion(@Param("id") Long id, @Param("teacherId") Long teacherId);

    /**
     * Returns one teacher's subjects.
     *
     * @param teacherId the teacher's id
     * @return the subjects, sorted by name
     */
    List<Subject> findByTeacherIdOrderByNameAsc(Long teacherId);

    /**
     * Tells whether a teacher already has a subject with this exact name.
     *
     * @param teacherId the teacher's id
     * @param name the subject name, already trimmed
     * @return {@code true} if the name is taken
     */
    boolean existsByTeacherIdAndName(Long teacherId, String name);

    /**
     * Counts the students who take a subject.
     *
     * @param subjectId the subject's id
     * @return the number of enrollments in the subject, 0 if none
     */
    @Query("select count(e) from Enrollment e where e.subject.id = :subjectId")
    long countEnrollments(@Param("subjectId") Long subjectId);
}
