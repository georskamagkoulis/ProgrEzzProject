package gr.skam.tutor.service;

import java.util.Optional;

import gr.skam.tutor.dto.BuildStatus;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.exception.ScheduleNotReadyException;

/**
 * The "make timetable" button and "one more", in two steps for a phone: the press starts the
 * work and answers at once, and the app then asks every few seconds how it is going (stage 5
 * decision 1). A build takes about a minute with 40 students, too long for one request over a
 * mobile network.
 *
 * <p>Each teacher has at most one piece of work waiting or running: a second press, of either
 * button, gets the one already under way. Builds of different teachers run one at a time.
 */
public interface TimetableBuilds {

    /**
     * Starts a build of the teacher's timetable and alternatives, as
     * {@link ScheduleService#generate(Long, java.util.function.Consumer)} does it.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the build just queued, or the teacher's work already under way
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean: at once, with no
     *         work started
     */
    BuildStatus start(Long teacherId);

    /**
     * Starts looking for one more alternative of the teacher's latest build, as
     * {@link ScheduleService#another(Long)} does it.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the work just queued, or the teacher's work already under way
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ScheduleNotReadyException if the readiness report is not clean: at once, with no
     *         work started
     */
    BuildStatus startAnother(Long teacherId);

    /**
     * Tells how the teacher's latest piece of work is going, or how it ended.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the latest; empty if the teacher started none since the server started
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    Optional<BuildStatus> latest(Long teacherId);

    /**
     * Reads the teacher's latest build as saved, whatever the server remembers of it: after a
     * restart, the drafts are still there. The locks it set aside are not saved with it.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the best timetable and the alternatives, cheapest first, with today's names;
     *         empty if the teacher never built one
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    Optional<TimetableChoices> saved(Long teacherId);
}
