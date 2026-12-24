package gr.skam.tutor.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import gr.skam.tutor.entity.ToldWeek;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores what each student was last told about single weeks. */
public interface ToldWeekRepository extends Repository<ToldWeek, ToldWeek.Key> {

    /**
     * Saves what a student was told, in place of what they were told before of the same week.
     *
     * @param told the week; must not be {@code null}
     * @return the saved week
     */
    ToldWeek save(ToldWeek told);

    /**
     * Finds what a teacher's students were last told of some weeks.
     *
     * @param teacherId the teacher's id
     * @param from the Monday of the first week
     * @return at most one for each student and week, in no particular order
     */
    @Query("select t from ToldWeek t, Student s where s.id = t.key.studentId "
            + "and s.teacher.id = :teacherId and t.key.weekStart >= :from")
    List<ToldWeek> findByTeacherFrom(@Param("teacherId") Long teacherId,
            @Param("from") LocalDate from);

    /**
     * Forgets where a student was told, unless it was at this address, as
     * {@link ToldHoursRepository#forgetOtherAddress} does.
     *
     * @param studentId the student
     * @param address the address they have now
     * @return how many weeks they were told of at another address
     */
    @Modifying
    @Query("update ToldWeek t set t.address = '' where t.key.studentId = :studentId "
            + "and t.address <> :address")
    int forgetOtherAddress(@Param("studentId") Long studentId, @Param("address") String address);

    /**
     * Forgets where students were told, if that email was given up long ago and is about to be
     * deleted: they do not count as told without it either.
     *
     * @param before only emails written before this moment
     * @return how many records changed
     */
    @Modifying
    @Query("update ToldWeek t set t.address = '' where exists (select e.id "
            + "from OutgoingEmail e where e.studentId = t.key.studentId and e.givenUp = true "
            + "and e.topic.kind = gr.skam.tutor.entity.EmailKind.WEEK_CHANGES "
            + "and e.topic.week = cast(t.key.weekStart as string) and e.createdAt < :before)")
    int forgetGivenUp(@Param("before") Instant before);

    /**
     * Deletes the weeks that began before a date.
     *
     * @param date the date
     * @return how many records were deleted
     */
    @Modifying
    @Query("delete from ToldWeek t where t.key.weekStart < :date")
    int deleteBefore(@Param("date") LocalDate date);
}
