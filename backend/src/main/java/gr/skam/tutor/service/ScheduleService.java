package gr.skam.tutor.service;

import java.util.Optional;
import java.util.function.Consumer;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.engine.TooManyOptionsException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.exception.TimetablesChangedException;
import org.springframework.dao.DataIntegrityViolationException;

/** The "make timetable" button. */
public interface ScheduleService {

    /**
     * Builds the teacher's weekly timetable from the data stored now, and up to two
     * alternatives, and saves them as a new build of drafts in place of the earlier drafts; the
     * active timetable stays as it is (see {@link TimetableService#activate}). An alternative
     * never places fewer lessons than the best, and moves at least a quarter of the lessons,
     * and at least three, of the best and of the alternative before it.
     *
     * <p>Takes about a minute with 40 students on a small machine; no database connection is
     * held meanwhile. The data is read once, as one snapshot, before the engine starts:
     * changes saved while it runs show up the next time. The best is saved first, as in
     * {@link #generate(Long, Consumer)}: if a student or subject of it is deleted while the
     * engine runs, the save fails and nothing changes; if the build changes after, it stops
     * and the best stays. Builds of one teacher must not run at once; {@link TimetableBuilds}
     * runs them one at a time.
     *
     * <p>The teacher's locked lessons stay exactly as locked and no student has a lesson at a
     * time forbidden to them; see {@link gr.skam.tutor.engine.Scheduler#schedule}. A lock that
     * cannot be kept, with today's data or with a newer lock, is set aside and listed, never
     * deleted: it is tried again in every build until the teacher unlocks it.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the saved drafts, with what did not fit listed in {@link Timetable#gaps()}, and
     *         the locks set aside
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean, including for
     *         an unknown teacher
     * @throws NoScheduleFoundException if the solver found nothing within its time limit
     * @throws TooManyOptionsException if the students' options are too many for the engine
     * @throws ResourceNotFoundException if the teacher was deleted while the engine ran
     * @throws TimetablesChangedException if the build changed after its best was saved
     * @throws DataIntegrityViolationException if a student or subject
     *         of the new timetables was deleted while the engine ran; what was saved stays
     */
    TimetableChoices generate(Long teacherId);

    /**
     * The same build, in parts: the best timetable is saved and handed over as soon as the
     * engine finds it, about a minute before the build ends, and then each alternative. Each
     * part replaces the one before; the last is what {@link #generate(Long)} returns.
     *
     * <p>The best is saved before the alternatives are sought. If the locks or forbidden
     * times change, or a deletion takes lessons out of the best, before an alternative is
     * saved, the build stops with {@link TimetablesChangedException} and what it saved stays:
     * the teacher builds again. Builds of one teacher must not run at once: the later would
     * replace the drafts of the earlier, which would then stop the same way.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param progress told of each part, on the thread of the build, with the best first and
     *                 the alternatives cheapest first; must not be {@code null}
     * @return the last part
     * @throws NullPointerException if an argument is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean
     * @throws NoScheduleFoundException if the solver found nothing within its time limit
     * @throws TooManyOptionsException if the students' options are too many for the engine
     * @throws ResourceNotFoundException if the teacher was deleted while the engine ran
     * @throws TimetablesChangedException if the build changed after its best was saved
     * @throws DataIntegrityViolationException if a student or subject of a new timetable
     *         was deleted while the engine ran; what was saved before stays
     */
    TimetableChoices generate(Long teacherId, Consumer<TimetableChoices> progress);

    /**
     * Builds one more alternative of the teacher's latest build, different enough from every
     * timetable of it, and saves it in that build. The server knows the build; the app only
     * asks. Like {@link #generate}, it reads the data stored now and holds no database
     * connection while the engine runs (about 20 seconds with 40 students).
     *
     * <p>What the alternative pays is measured against the best timetable as it was saved.
     * If preferences or travel times changed since the build, that comparison is off: build
     * again. Two presses at once give one alternative; the other fails.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the alternative; empty if no timetable that places as many lessons as the best
     *         differs enough, or the engine found none within its limit
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown or never built a timetable
     * @throws TimetablesChangedException if a deletion took lessons out of the best timetable,
     *         the teacher's locked lessons, forbidden times or wishes changed since the build,
     *         a lock the best timetable keeps no longer fits the data (the alternative would set it
     *         aside, while the build said its timetables keep it), or,
     *         while the engine ran, a new build replaced the drafts or another request added
     *         an alternative; nothing is saved
     * @throws ScheduleNotReadyException if the readiness report is not clean
     * @throws TooManyOptionsException if the students' options are too many for the engine
     * @throws DataIntegrityViolationException if a student or subject of the new timetable
     *         was deleted while the engine ran; nothing is saved
     */
    Optional<Alternative> another(Long teacherId);
}
