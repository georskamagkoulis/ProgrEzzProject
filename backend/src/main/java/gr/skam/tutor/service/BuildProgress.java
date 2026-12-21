package gr.skam.tutor.service;

import java.util.List;
import java.util.Objects;

import gr.skam.tutor.dto.BuildStatus.Failure;
import gr.skam.tutor.dto.BuildStatus.Kind;
import gr.skam.tutor.dto.BuildStatus.State;
import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.SetAsideReason;
import gr.skam.tutor.dto.TimetableChoices;

/**
 * What the {@link BuildBoard} keeps of a piece of work: how far it is, and ids, never names.
 * The timetables are read from the database each time they are shown, so that a student the
 * teacher erases is gone from them at once, and a timetable that needs rebuilding says so.
 *
 * @param kind a build or one more
 * @param state how far it is
 * @param failure why it failed; {@code null} unless it failed
 * @param bestId the best timetable of the build, once saved; {@code null} before. One more
 *               keeps that of the build before it, if the board still knows it
 * @param setAside the locks the build set aside, which are not saved with the drafts
 * @param noMoreAlternatives of one more: done, and no timetable differed enough
 */
record BuildProgress(Kind kind, State state, Failure failure, Long bestId,
        List<SetAside> setAside, boolean noMoreAlternatives) {

    /** A set-aside lock by id: the lock itself is read again when shown. */
    record SetAside(long lockId, SetAsideReason reason, List<Long> conflictsWithLockIds) {

        SetAside {
            Objects.requireNonNull(reason, "reason");
            conflictsWithLockIds = List.copyOf(conflictsWithLockIds);
        }
    }

    BuildProgress {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(state, "state");
        setAside = List.copyOf(setAside);
    }

    /** New work waiting its turn; one more stays with the build before it. */
    static BuildProgress queued(Kind kind, BuildProgress before) {
        if (kind == Kind.ANOTHER && before != null) {
            return new BuildProgress(kind, State.QUEUED, null, before.bestId(),
                    before.setAside(), false);
        }
        return new BuildProgress(kind, State.QUEUED, null, null, List.of(), false);
    }

    boolean underway() {
        return state == State.QUEUED || state == State.RUNNING;
    }

    BuildProgress running() {
        return with(State.RUNNING, null);
    }

    /** The build saved its best, and maybe alternatives: they are read from the database. */
    BuildProgress saved(TimetableChoices choices) {
        List<SetAside> locks = choices.setAsideLocks().stream()
                .map(BuildProgress::byId)
                .toList();
        return new BuildProgress(kind, State.RUNNING, null, choices.best().id(), locks, false);
    }

    BuildProgress done(boolean noneDiffers) {
        return new BuildProgress(kind, State.DONE, null, bestId, setAside, noneDiffers);
    }

    BuildProgress failed(Failure why) {
        return with(State.FAILED, why);
    }

    private BuildProgress with(State next, Failure why) {
        return new BuildProgress(kind, next, why, bestId, setAside, false);
    }

    private static SetAside byId(SetAsideLock lock) {
        return new SetAside(lock.lock().id(), lock.reason(), lock.conflictsWithLockIds());
    }
}
