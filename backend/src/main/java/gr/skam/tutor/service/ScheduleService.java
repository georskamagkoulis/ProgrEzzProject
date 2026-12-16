package gr.skam.tutor.service;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;

/** The "make timetable" button. */
public interface ScheduleService {

    /**
     * Builds the teacher's weekly timetable from the data stored now. Nothing is saved.
     *
     * <p>May take up to the engine's time limit, several seconds; no database connection is
     * held meanwhile. The data is read once, as one snapshot, before the engine starts:
     * changes saved while it runs show up the next time.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the timetable, with what did not fit listed in {@link Timetable#gaps()}
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean, including for
     *         an unknown teacher
     * @throws NoScheduleFoundException if the solver found nothing within its time limit
     */
    Timetable generate(Long teacherId);
}
