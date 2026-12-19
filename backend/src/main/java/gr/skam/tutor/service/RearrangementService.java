package gr.skam.tutor.service;

import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;

/** Rearranges one week of the active timetable when lessons are cancelled. */
public interface RearrangementService {

    /**
     * Proposes the week after one or two cancellations; see
     * {@link gr.skam.tutor.engine.Rearranger#rearrange} for what may move and where. Saves
     * nothing. Works on the data stored now, read as one snapshot before the engine starts; no
     * database connection is held while it runs.
     *
     * <p>In the current week, lessons that have already started stay as they are. The limit of
     * two counts the cancellations of one call: earlier calls for the same week are not known.
     *
     * <p>The teacher's locks are for builds and are ignored here: a locked lesson may move on a day
     * with a cancellation. If deletions took lessons or students out of the active timetable
     * ({@code needsRebuild}), the week is rearranged with what is left.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param input the week and its cancelled lessons; must not be {@code null}
     * @return the proposed week, with names
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvalidScheduleDataException if a part is missing, the week does not start on a
     *         Monday, there are more than two cancellations, or a lesson is repeated or has
     *         already started (as every lesson of a past week has)
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable,
     *         or a cancelled lesson is not in it
     * @throws ScheduleNotReadyException if the teacher's hours, the lesson lengths, the
     *         school's region or a travel time between the regions of the active timetable's
     *         students and the school is missing; neither a new student nor a preference that
     *         no longer fits causes it
     * @throws NoScheduleFoundException if the active timetable itself no longer obeys the
     *         rules with today's data (the school's hours or a travel time changed), or the
     *         engine found no week within its work limit
     */
    RearrangedWeek rearrange(Long teacherId, CancellationsInput input);
}
