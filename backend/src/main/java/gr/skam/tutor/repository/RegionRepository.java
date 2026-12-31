package gr.skam.tutor.repository;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.entity.Region;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Stores the regions. The ready ones come only from Flyway migrations; teachers add and delete
 * their own. There is no way to find a region by its id alone: it could be another teacher's.
 * What a teacher may use is in {@link TeacherRegionRepository}.
 */
public interface RegionRepository extends Repository<Region, Long> {

    /**
     * Returns a reference to a region without reading it, to set a foreign key. The region is
     * read only if a property other than its id is used.
     *
     * @param id the id of a region known to exist and to be one the teacher may use
     * @return a reference; using it for a missing region fails with an
     *         {@code EntityNotFoundException}
     */
    Region getReferenceById(Long id);

    /**
     * Saves a region that a teacher added.
     *
     * @param region the region; must not be {@code null}
     * @return the saved region, with its id
     */
    Region save(Region region);

    /**
     * Deletes a region that a teacher added; the database refuses it while something refers to
     * it.
     *
     * @param region the region; must not be {@code null}
     */
    void delete(Region region);

    /**
     * Tells whether a saved lesson or a lock is in a region, also of a timetable no longer
     * shown: its row must stay then.
     *
     * @param id the region's id
     * @return {@code true} if one is
     */
    @Query("""
            select count(r) > 0 from Region r where r.id = :id
            and (exists (select 1 from SavedLesson l where l.home.regionId = r.id)
                 or exists (select 1 from LockedLesson k where k.home.regionId = r.id))
            """)
    boolean isMentioned(@Param("id") Long id);

    /**
     * Finds a ready region by its exact name, such as Γαλάτσι.
     *
     * @param name the region's name
     * @return the region, or empty if no ready one has that name
     */
    @Query("select r from Region r where r.name = :name and r.teacherId is null")
    Optional<Region> findByName(@Param("name") String name);

    /**
     * Returns the ready regions.
     *
     * @return the regions of the migrations, in no particular order
     */
    @Query("select r from Region r where r.teacherId is null")
    List<Region> findReady();

    /**
     * Returns every region whose name a teacher may see: the ready ones and their own, also
     * those no longer chosen, which an old lock may still name.
     *
     * @param teacherId the teacher's id
     * @return the regions, in no particular order
     */
    @Query("select r from Region r where r.teacherId is null or r.teacherId = :teacherId")
    List<Region> findVisibleTo(@Param("teacherId") Long teacherId);
}
