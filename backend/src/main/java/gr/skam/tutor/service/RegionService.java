package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.OwnRegion;
import gr.skam.tutor.dto.RegionInput;
import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.RegionInUseException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/**
 * The regions a teacher works in: the only ones their students, school and travel times can
 * refer to.
 *
 * <p>Every argument must be non-null; a {@code null} is a programming error and throws
 * {@link NullPointerException}.
 */
public interface RegionService {

    /**
     * Returns the regions the teacher works in.
     *
     * @param teacherId the teacher
     * @return the regions, in Greek alphabetical order; none for a new teacher
     */
    List<OwnRegion> regions(Long teacherId);

    /**
     * Returns the regions every teacher finds ready, to choose from by name.
     *
     * @return the ready regions, in Greek alphabetical order
     */
    List<RegionOption> ready();

    /**
     * Adds a region by name. If a ready region has that name, whatever the accents and capitals,
     * the teacher gets that one; otherwise a new one, that no other teacher sees.
     *
     * @param teacherId the teacher
     * @param input the name
     * @return the region added
     * @throws ResourceNotFoundException if the teacher does not exist
     * @throws InvalidScheduleDataException if the name is missing, too long or has a digit, the
     *         teacher has that region already, or has as many as allowed
     */
    OwnRegion add(Long teacherId, RegionInput input);

    /**
     * Corrects the name of a region the teacher added. Everything that refers to it stays.
     *
     * @param teacherId the teacher
     * @param regionId one of the teacher's regions
     * @param input the new name
     * @throws ResourceNotFoundException if the teacher does not work in that region
     * @throws InvalidScheduleDataException if the region is a ready one, the name is not valid,
     *         or another region, ready or of the teacher, has it
     */
    void rename(Long teacherId, Long regionId, RegionInput input);

    /**
     * Removes a region from the teacher's, with its travel times and the teacher's wish
     * about it.
     *
     * @param teacherId the teacher
     * @param regionId one of the teacher's regions
     * @throws ResourceNotFoundException if the teacher does not work in that region
     * @throws RegionInUseException if a student lives there, the school is there, a saved
     *         timetable has a lesson there, or it is the last one while the form is open
     */
    void remove(Long teacherId, Long regionId);
}
