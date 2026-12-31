package gr.skam.tutor.repository;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.TeacherRegion;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stores which regions each teacher works in. */
public interface TeacherRegionRepository extends Repository<TeacherRegion, Long> {

    /**
     * Saves a choice.
     *
     * @param choice the choice; must not be {@code null}
     * @return the saved choice
     */
    TeacherRegion save(TeacherRegion choice);

    /**
     * Deletes a choice; the region itself stays.
     *
     * @param choice the choice; must not be {@code null}
     */
    void delete(TeacherRegion choice);

    /**
     * Finds one of a teacher's choices. Empty for a region of another teacher, so an id taken
     * from someone else's data cannot be used.
     *
     * @param teacherId the teacher's id
     * @param regionId the region's id
     * @return the choice, or empty if the teacher does not work there
     */
    Optional<TeacherRegion> findByTeacherIdAndRegionId(Long teacherId, Long regionId);

    /**
     * Tells whether a teacher works in a region.
     *
     * @param teacherId the teacher's id
     * @param regionId the region's id
     * @return {@code true} if it is one of the teacher's choices
     */
    boolean existsByTeacherIdAndRegionId(Long teacherId, Long regionId);

    /**
     * Returns the regions a teacher works in.
     *
     * @param teacherId the teacher's id
     * @return the regions, in no particular order; none for an unknown teacher
     */
    @Query("select t.region from TeacherRegion t where t.teacherId = :teacherId")
    List<Region> findRegions(@Param("teacherId") Long teacherId);

    /**
     * Tells whether a teacher works anywhere yet.
     *
     * @param teacherId the teacher's id
     * @return {@code true} if there is at least one choice
     */
    boolean existsByTeacherId(Long teacherId);
}
