package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.RegionWish;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores on which days teachers would like to go to a region. */
public interface RegionWishRepository extends Repository<RegionWish, Long> {

    /**
     * Saves wishes.
     *
     * @param wishes the wishes; must not be or hold {@code null}
     * @param <S> the type of the wishes
     * @return the saved wishes
     */
    <S extends RegionWish> List<S> saveAll(Iterable<S> wishes);

    /**
     * Returns a teacher's wishes about regions.
     *
     * @param teacherId the teacher's id
     * @return the wishes, by region id
     */
    List<RegionWish> findByTeacherIdOrderByRegionId(Long teacherId);

    /**
     * Deletes a teacher's wishes about regions, at once, so new ones for the same regions do
     * not clash with them. Clears the persistence context: load again what is still needed.
     *
     * @param teacherId the teacher's id
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from RegionWish w where w.teacherId = :teacherId")
    void deleteByTeacherId(@Param("teacherId") Long teacherId);

    /**
     * Deletes a teacher's wish about one region, if there is one. Clears the persistence
     * context, as {@link #deleteByTeacherId}.
     *
     * @param teacherId the teacher's id
     * @param regionId the region's id
     * @return how many were deleted, 0 or 1
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from RegionWish w where w.teacherId = :teacherId and w.regionId = :regionId")
    int deleteByTeacherIdAndRegionId(@Param("teacherId") Long teacherId,
            @Param("regionId") Long regionId);
}
