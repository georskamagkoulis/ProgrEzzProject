package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.TravelTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores the travel times between regions of teachers. */
public interface TravelTimeRepository extends JpaRepository<TravelTime, Long> {

    /**
     * Returns every travel time one teacher has entered.
     *
     * @param teacherId the teacher's id
     * @return the travel times, in no particular order; each region pair appears once
     */
    List<TravelTime> findByTeacherId(Long teacherId);

    /**
     * Deletes all travel times of one teacher at once, before new ones are saved. A bulk JPQL
     * delete runs immediately, so the unique region pairs do not clash with the new rows.
     *
     *
     * <p>Also clears the persistence context, so no entity read earlier in the transaction
     * stays managed after its row is gone. Entities loaded before the call are detached:
     * load them again, or take a reference, if they are still needed.
     * @param teacherId the teacher's id
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TravelTime t where t.teacher.id = :teacherId")
    void deleteByTeacherId(@Param("teacherId") Long teacherId);

    /**
     * Deletes the travel times of one teacher from and to a region. Clears the persistence
     * context, as {@link #deleteByTeacherId}.
     *
     * @param teacherId the teacher's id
     * @param regionId the region's id
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TravelTime t where t.teacher.id = :teacherId "
            + "and (t.fromRegion.id = :regionId or t.toRegion.id = :regionId)")
    void deleteByTeacherIdAndRegionId(@Param("teacherId") Long teacherId,
            @Param("regionId") Long regionId);
}
