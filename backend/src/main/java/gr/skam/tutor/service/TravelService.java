package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/** Regions and a teacher's travel times between them. */
public interface TravelService {

    /**
     * Returns every region, for pick lists.
     *
     * @return all regions, in Greek alphabetical order
     */
    List<RegionOption> regions();

    /**
     * Replaces the teacher's travel times. Pairs still missing are listed by
     * {@link ReadinessService#check}.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param input one entry per region pair, in either order; must not be {@code null}
     * @throws NullPointerException if an argument is {@code null}, a programming error
     * @throws ResourceNotFoundException if the teacher does not exist
     * @throws InvalidScheduleDataException if a value is missing, a region is unknown, an
     *         entry goes from a region to itself, a pair repeats, or minutes are out of range
     */
    void replaceTravelTimes(Long teacherId, TravelTimesInput input);

    /**
     * Returns the teacher's travel times, as {@link #replaceTravelTimes} takes them.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return one entry per known pair, by region id; none for an unknown teacher
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    TravelTimesInput travelTimes(Long teacherId);
}
