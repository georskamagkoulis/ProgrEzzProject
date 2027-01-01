package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.DayWish;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores how many lessons teachers would like to have on a day at most. */
public interface DayWishRepository extends Repository<DayWish, Long> {

    /**
     * Saves wishes.
     *
     * @param wishes the wishes; must not be or hold {@code null}
     * @param <S> the type of the wishes
     * @return the saved wishes
     */
    <S extends DayWish> List<S> saveAll(Iterable<S> wishes);

    /**
     * Returns a teacher's wishes about days.
     *
     * @param teacherId the teacher's id
     * @return the wishes, Monday first
     */
    List<DayWish> findByTeacherIdOrderByDay(Long teacherId);

    /**
     * Deletes a teacher's wishes about days, at once, so new ones for the same days do not
     * clash with them. Clears the persistence context: load again what is still needed.
     *
     * @param teacherId the teacher's id
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from DayWish w where w.teacherId = :teacherId")
    void deleteByTeacherId(@Param("teacherId") Long teacherId);
}
