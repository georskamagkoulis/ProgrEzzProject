package gr.skam.tutor.service;

import java.util.Objects;

import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.TeacherRegion;
import gr.skam.tutor.exception.RegionInUseException;
import gr.skam.tutor.exception.RegionUse;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.RegionRepository;
import gr.skam.tutor.repository.TeacherRegionRepository;
import gr.skam.tutor.repository.TravelTimeRepository;
import org.springframework.stereotype.Component;

/** Removes one of a teacher's regions. Runs inside the caller's transaction, under its lock. */
@Component
class RegionRemoval {

    private final TeacherRegionRepository choices;
    private final RegionRepository regions;
    private final RegionUses uses;
    private final TravelTimeRepository trips;
    private final SavedWishes wishes;

    RegionRemoval(TeacherRegionRepository choices, RegionRepository regions, RegionUses uses,
            TravelTimeRepository trips, SavedWishes wishes) {
        this.choices = choices;
        this.regions = regions;
        this.uses = uses;
        this.trips = trips;
        this.wishes = wishes;
    }

    /**
     * Removes the region, its trips and the teacher's wish about it.
     *
     * @throws ResourceNotFoundException if the teacher does not work there
     * @throws RegionInUseException if something still needs it; nothing was removed
     */
    void remove(Long teacherId, Long regionId) {
        chosen(teacherId, regionId);
        RegionUse use = uses.of(teacherId, regionId);
        if (use.isNeeded()) {
            throw new RegionInUseException(regionId, use);
        }
        trips.deleteByTeacherIdAndRegionId(teacherId, regionId);
        wishes.forgetRegion(teacherId, regionId);

        // Read again: the bulk deletes clear what was read before them.
        TeacherRegion choice = chosen(teacherId, regionId);
        Region region = choice.getRegion();
        choices.delete(choice);
        // A lock at the old home of a student who moved stays listed, with the region's name,
        // until the teacher removes it; so the region stays too, out of every list of choices.
        if (region.isAddedByTeacher() && !regions.isMentioned(regionId)) {
            regions.delete(region);
        }
    }

    /** The teacher's choice; another teacher's region is as unknown as one that never was. */
    TeacherRegion chosen(Long teacherId, Long regionId) {
        Objects.requireNonNull(regionId, "regionId");
        return choices.findByTeacherIdAndRegionId(teacherId, regionId)
                .orElseThrow(() -> new ResourceNotFoundException("region " + regionId));
    }
}
