package gr.skam.tutor.repository;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.entity.Region;
import org.springframework.data.repository.Repository;

/**
 * Reads the shared list of regions. Read-only: regions come only from Flyway migrations,
 * so this interface has no save or delete methods.
 */
public interface RegionRepository extends Repository<Region, Long> {

    /**
     * Finds a region by its id.
     *
     * @param id the region's id
     * @return the region, or empty if there is none with that id
     */
    Optional<Region> findById(Long id);

    /**
     * Finds a region by its exact name, such as Γαλάτσι.
     *
     * @param name the region's name
     * @return the region, or empty if the name is unknown
     */
    Optional<Region> findByName(String name);

    /**
     * Returns every region, for pick lists.
     *
     * @return all regions, sorted by name in the database's collation (see
     *         {@link StudentRepository#findByTeacherIdOrderByContactFullNameAsc} on accents)
     */
    List<Region> findAllByOrderByNameAsc();
}
