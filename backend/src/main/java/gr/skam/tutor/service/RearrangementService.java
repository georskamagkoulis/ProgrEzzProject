package gr.skam.tutor.service;

import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.SeenWeek;
import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.exception.SolverBusyException;
import gr.skam.tutor.exception.WeekChangedException;

/** Rearranges one week of the active timetable when lessons are cancelled. */
public interface RearrangementService {

    /**
     * Proposes the week after one or two cancellations; see
     * {@link gr.skam.tutor.engine.Rearranger#rearrange} for what may move and where. Saves
     * nothing. Works on the data stored now, read as one snapshot before the engine starts; no
     * database connection is held while it runs.
     *
     * <p>In the current week, lessons that have already started stay as they are. If changes
     * of the week were confirmed earlier, it starts from the week as they left it, and their
     * cancellations count towards the limit of two.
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
     *         Monday, it would have more than two cancellations, or a lesson is repeated, no
     *         longer takes place this week or has already started (as every lesson of a
     *         past week has)
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable,
     *         or a cancelled lesson is not in it
     * @throws ScheduleNotReadyException if the teacher's hours, the lesson lengths, the
     *         school's region or a travel time between the regions of the active timetable's
     *         students and the school is missing; neither a new student nor a preference that
     *         no longer fits causes it
     * @throws NoScheduleFoundException if the active timetable itself no longer obeys the
     *         rules with today's data (the school's hours or a travel time changed), or the
     *         engine found no week within its work limit
     * @throws SolverBusyException if another request of the same teacher is being worked out,
     *         or, after a wait of some seconds, too many of other teachers still are
     */
    RearrangedWeek rearrange(Long teacherId, CancellationsInput input);

    /**
     * Saves the week the teacher saw proposed, for that week only. Works the proposal out again
     * from the data stored now and saves it only if it is the one the teacher saw: nobody is
     * told a time the teacher did not approve. What has begun is judged once, at the start of
     * the call.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param input the same cancellations the proposal was made for; must not be {@code null}
     * @param seen the week before and after, as the proposal showed it; must not be
     *             {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws WeekChangedException if the week is not the one the proposal started from (after
     *         a double press it never is), the proposal would be another one now, or the
     *         data changed while it was worked out; nothing is saved
     * @throws InvalidScheduleDataException as for {@link #rearrange}
     * @throws ResourceNotFoundException as for {@link #rearrange}
     * @throws ScheduleNotReadyException as for {@link #rearrange}
     * @throws NoScheduleFoundException as for {@link #rearrange}
     * @throws SolverBusyException as for {@link #rearrange}; an earlier confirmation of the
     *         same week may be the one being worked out, and may still be saved
     */
    void confirm(Long teacherId, CancellationsInput input, SeenWeek seen);
}
