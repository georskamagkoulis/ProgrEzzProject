package gr.skam.tutor.repository;

import java.util.Optional;

import gr.skam.tutor.entity.StudentForm;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores the link of each teacher's student form. */
public interface StudentFormRepository extends Repository<StudentForm, Long> {

    /**
     * Finds a teacher's form.
     *
     * @param teacherId the teacher
     * @return the form, open or closed; empty if the teacher never opened one
     */
    Optional<StudentForm> findById(Long teacherId);

    /**
     * Saves a form.
     *
     * @param form the form; must not be {@code null}
     * @return the saved form, the instance to use from now on
     */
    StudentForm save(StudentForm form);

    /**
     * Finds whose form a link opens. Reads only the id, always from the database, so it can be
     * asked again after waiting for a lock.
     *
     * @param token the secret part of the link
     * @return the teacher's id; empty if the link is unknown, replaced or closed
     */
    @Query("select f.teacherId from StudentForm f where f.token = :token and f.open = true")
    Optional<Long> findTeacherOfOpenForm(@Param("token") String token);
}
