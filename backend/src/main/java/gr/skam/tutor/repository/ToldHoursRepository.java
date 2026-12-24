package gr.skam.tutor.repository;

import java.time.Instant;
import java.util.List;

import gr.skam.tutor.entity.ToldHours;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores the weekly hours each student was last told. */
public interface ToldHoursRepository extends Repository<ToldHours, Long> {

    /**
     * Saves what a student was told, in place of what they were told before. The id is
     * assigned, not generated, so Spring Data merges it.
     *
     * @param told the hours; must not be {@code null}
     * @return the saved hours
     */
    ToldHours save(ToldHours told);

    /**
     * Finds what a teacher's students were last told.
     *
     * @param teacherId the teacher's id
     * @return at most one for each student, in no particular order
     */
    @Query("select t from ToldHours t, Student s "
            + "where s.id = t.studentId and s.teacher.id = :teacherId")
    List<ToldHours> findByTeacher(@Param("teacherId") Long teacherId);

    /**
     * Forgets where a student was told their hours, unless it was at this address: at once in the
     * database. That they were told something stays known.
     *
     * @param studentId the student
     * @param address the address they have now
     * @return 0 if they were never told, or were told at this address
     */
    @Modifying
    @Query("update ToldHours t set t.address = '' where t.studentId = :studentId "
            + "and t.address <> :address")
    int forgetOtherAddress(@Param("studentId") Long studentId, @Param("address") String address);

    /**
     * Forgets where students were told their hours, if that email was given up long ago and is
     * about to be deleted: they do not count as told without it either.
     *
     * @param before only emails written before this moment
     * @return how many records changed
     */
    @Modifying
    @Query("update ToldHours t set t.address = '' where exists (select e.id "
            + "from OutgoingEmail e where e.studentId = t.studentId and e.givenUp = true "
            + "and e.topic.kind = gr.skam.tutor.entity.EmailKind.WEEKLY_HOURS "
            + "and e.createdAt < :before)")
    int forgetGivenUp(@Param("before") Instant before);
}
