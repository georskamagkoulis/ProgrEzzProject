package gr.skam.tutor.dto;

import java.util.Objects;

/**
 * Where the teacher's latest build, or "one more", stands. The app asks again every few
 * seconds while it is under way, and shows the best timetable as soon as it is there.
 *
 * @param kind a new build, or one more alternative of the latest build
 * @param state waiting behind the builds of other teachers, running, done or failed
 * @param choices the build as saved now, read from the database with today's names: the best
 *                and the alternatives found so far, cheapest first. {@code null} until a
 *                build saved its best, and once a newer build replaced it. One more shows the
 *                build it adds to. A build that failed after saving its best still shows it
 * @param noMoreAlternatives of one more: done, and no timetable that places as many lessons
 *                differs enough from those of the build
 * @param failure why it failed; {@code null} unless it failed
 */
public record BuildStatus(Kind kind, State state, TimetableChoices choices,
        boolean noMoreAlternatives, Failure failure) {

    /** What the teacher asked for. */
    public enum Kind {
        /** "Make timetable": a new build in place of the drafts. */
        BUILD,
        /** One more alternative of the latest build. */
        ANOTHER
    }

    /** How far the work is. */
    public enum State {
        /** Waiting for the build of another teacher: one runs at a time. */
        QUEUED,
        /** The engine is working on it. */
        RUNNING,
        /** Finished; nothing more will change. */
        DONE,
        /** Stopped with a {@link Failure}. */
        FAILED
    }

    /** Why the work stopped; the app shows each in Greek. */
    public enum Failure {
        /** Data was taken away meanwhile and is missing again: see the readiness report. */
        NOT_READY,
        /** The engine found no timetable within its time limit. */
        NOTHING_FOUND,
        /** The students, with all the hours they can make, are too many for the engine. */
        TOO_MANY_OPTIONS,
        /**
         * The data changed while the engine ran: a new build, other locks, forbidden times or
         * wishes, or a deletion that took lessons out of the best timetable. Build again.
         */
        CHANGED_MEANWHILE,
        /** One more, but there is no build yet (or the teacher's account was deleted). */
        NO_BUILD,
        /** Anything else; the server's log says what. */
        SERVER_ERROR
    }

    /**
     * Checks that the kind and state are there.
     *
     * @throws NullPointerException if {@code kind} or {@code state} is {@code null}
     */
    public BuildStatus {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(state, "state");
    }
}
