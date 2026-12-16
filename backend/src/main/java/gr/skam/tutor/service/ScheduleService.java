package gr.skam.tutor.service;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import org.springframework.dao.DataIntegrityViolationException;

/** The "make timetable" button. */
public interface ScheduleService {

    /**
     * Builds the teacher's weekly timetable from the data stored now and saves it as a draft,
     * in place of earlier drafts; the active timetable stays as it is (see
     * {@link TimetableService#activate}).
     *
     * <p>May take up to the engine's time limit, several seconds; no database connection is
     * held meanwhile. The data is read once, as one snapshot, before the engine starts:
     * changes saved while it runs show up the next time. If a student or subject of the new
     * timetable is deleted while the engine runs, the save fails and nothing changes. Two
     * presses at once run their saves one after the other; each gets its own draft back, and
     * the drafts of the later one replace those of the earlier.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the saved draft, with what did not fit listed in {@link Timetable#gaps()}
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean, including for
     *         an unknown teacher
     * @throws NoScheduleFoundException if the solver found nothing within its time limit
     * @throws ResourceNotFoundException if the teacher was deleted while the engine ran
     * @throws DataIntegrityViolationException if a student or subject
     *         of the new timetable was deleted while the engine ran; nothing is saved
     */
    Timetable generate(Long teacherId);
}
