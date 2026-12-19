package gr.skam.tutor.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;

/** Stores students together with their enrollments and time preferences (cascade). */
public interface StudentRepository extends JpaRepository<Student, Long> {

    /**
     * Finds one of a teacher's students. Empty for another teacher's student, so changing an
     * id in a request cannot reveal someone else's data.
     *
     * @param id the student's id
     * @param teacherId the id of the teacher who must own the student
     * @return the student, or empty if it does not exist or belongs to another teacher
     */
    Optional<Student> findByIdAndTeacherId(Long id, Long teacherId);

    /**
     * Returns one teacher's students.
     *
     * @param teacherId the teacher's id
     * @return the students, sorted by name in the database's collation; where accented names
     *         such as Άννα fall depends on the database, so screens that show names to people
     *         sort them again with Greek rules
     */
    List<Student> findByTeacherIdOrderByContactFullNameAsc(Long teacherId);

    /**
     * Returns some of one teacher's students.
     *
     * @param teacherId the teacher's id
     * @param ids the students wanted; another teacher's student is left out
     * @return the students found, in no particular order
     */
    List<Student> findByTeacherIdAndIdIn(Long teacherId, Collection<Long> ids);

    /**
     * Tells whether a teacher already has a student with this email.
     *
     * @param teacherId the teacher's id
     * @param email the email in the form of {@link gr.skam.tutor.entity.Emails#normalize}
     * @return {@code true} if the email is taken among this teacher's students
     */
    boolean existsByTeacherIdAndContactEmail(Long teacherId, String email);
}
