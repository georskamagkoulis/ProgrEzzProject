package gr.skam.tutor.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.BuildStatus;
import gr.skam.tutor.dto.BuildStatus.Failure;
import gr.skam.tutor.dto.BuildStatus.Kind;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.engine.TooManyOptionsException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.exception.TimetablesChangedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Starts builds on the {@link BuildQueue}, keeps how far they are on the {@link BuildBoard},
 * and shows them with the timetables as saved now ({@link SavedBuilds}). Not transactional:
 * the services it calls open their own short transactions, and none may stay open while the
 * solver runs.
 */
@Service
class DefaultTimetableBuilds implements TimetableBuilds {

    private static final Logger LOG = LoggerFactory.getLogger(DefaultTimetableBuilds.class);
    private static final String TEACHER_ID = "teacherId";

    private final ReadinessService readiness;
    private final ScheduleService schedules;
    private final BuildBoard board;
    private final BuildQueue queue;
    private final SavedBuilds savedBuilds;

    DefaultTimetableBuilds(ReadinessService readiness, ScheduleService schedules,
            BuildBoard board, BuildQueue queue, SavedBuilds saved) {
        this.readiness = readiness;
        this.schedules = schedules;
        this.board = board;
        this.queue = queue;
        this.savedBuilds = saved;
    }

    /** One press: the teacher's and its number on the board. */
    private record Work(Long teacherId, long number, Kind kind) {
    }

    @Override
    public BuildStatus start(Long teacherId) {
        return begin(teacherId, Kind.BUILD);
    }

    @Override
    public BuildStatus startAnother(Long teacherId) {
        return begin(teacherId, Kind.ANOTHER);
    }

    @Override
    public Optional<BuildStatus> latest(Long teacherId) {
        Objects.requireNonNull(teacherId, TEACHER_ID);
        return board.latest(teacherId).map(progress -> show(teacherId, progress));
    }

    @Override
    public Optional<TimetableChoices> saved(Long teacherId) {
        Objects.requireNonNull(teacherId, TEACHER_ID);
        return savedBuilds.latest(teacherId, Optional.empty(), List.of());
    }

    private BuildStatus begin(Long teacherId, Kind kind) {
        Objects.requireNonNull(teacherId, TEACHER_ID);
        boolean underway = board.latest(teacherId).filter(BuildProgress::underway).isPresent();
        if (!underway) {
            // Here, not only in the build: missing data is answered at once, not after a wait.
            if (!readiness.check(teacherId).isReady()) {
                throw new ScheduleNotReadyException(teacherId);
            }
            board.queue(teacherId, kind)
                    .ifPresent(number -> enqueue(new Work(teacherId, number, kind)));
        }
        return latest(teacherId).orElseThrow();
    }

    private void enqueue(Work work) {
        try {
            queue.enqueue(() -> run(work));
        } catch (TaskRejectedException rejected) {
            // Only while the server shuts down; the work must not wait forever.
            fail(work, Failure.SERVER_ERROR, rejected);
            throw rejected;
        }
    }

    /**
     * Runs the work and writes how it ended. Failures the teacher can act on become a
     * {@link Failure}; anything else is logged by the queue, and the teacher sees a server
     * error instead of a build that runs forever.
     */
    private void run(Work work) {
        board.update(work.teacherId(), work.number(), BuildProgress::running);
        try {
            if (work.kind() == Kind.BUILD) {
                schedules.generate(work.teacherId(), choices -> board.update(work.teacherId(),
                        work.number(), progress -> progress.saved(choices)));
                board.update(work.teacherId(), work.number(), progress -> progress.done(false));
            } else {
                boolean none = schedules.another(work.teacherId()).isEmpty();
                board.update(work.teacherId(), work.number(), progress -> progress.done(none));
            }
        } catch (ScheduleNotReadyException notReady) {
            fail(work, Failure.NOT_READY, notReady);
        } catch (NoScheduleFoundException nothing) {
            fail(work, Failure.NOTHING_FOUND, nothing);
        } catch (TooManyOptionsException tooMany) {
            fail(work, Failure.TOO_MANY_OPTIONS, tooMany);
        } catch (TimetablesChangedException | DataIntegrityViolationException changed) {
            // The second: a student or subject of the new timetables was deleted meanwhile.
            fail(work, Failure.CHANGED_MEANWHILE, changed);
        } catch (ResourceNotFoundException noBuild) {
            fail(work, Failure.NO_BUILD, noBuild);
        } finally {
            // Only if nothing above ended it: an exception no one foresaw.
            board.update(work.teacherId(), work.number(),
                    progress -> progress.failed(Failure.SERVER_ERROR));
        }
    }

    private void fail(Work work, Failure failure, RuntimeException cause) {
        // The kind of exception only: the database's message may repeat a student's data.
        LOG.info("Build of teacher {} failed ({}): {}", work.teacherId(), failure,
                cause.getClass().getSimpleName());
        board.update(work.teacherId(), work.number(), progress -> progress.failed(failure));
    }

    /** A build shows only its own timetables: none until its best is saved. */
    private BuildStatus show(Long teacherId, BuildProgress progress) {
        boolean nothingSavedYet = progress.kind() == Kind.BUILD && progress.bestId() == null;
        TimetableChoices choices = nothingSavedYet ? null : savedBuilds
                .latest(teacherId, Optional.ofNullable(progress.bestId()), progress.setAside())
                .orElse(null);
        return new BuildStatus(progress.kind(), progress.state(), choices,
                progress.noMoreAlternatives(), progress.failure());
    }
}
