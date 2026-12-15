package gr.skam.tutor.repository;

import java.util.List;

import gr.skam.tutor.entity.TravelTime;
import org.springframework.data.jpa.repository.JpaRepository;

/** Stores the travel times between regions of teachers. */
public interface TravelTimeRepository extends JpaRepository<TravelTime, Long> {

    /**
     * Returns every travel time one teacher has entered.
     *
     * @param teacherId the teacher's id
     * @return the travel times, in no particular order; each region pair appears once
     */
    List<TravelTime> findByTeacherId(Long teacherId);
}
