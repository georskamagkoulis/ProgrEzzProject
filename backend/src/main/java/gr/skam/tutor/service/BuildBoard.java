package gr.skam.tutor.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.UnaryOperator;

import gr.skam.tutor.dto.BuildStatus.Kind;
import org.springframework.stereotype.Component;

/**
 * The latest piece of work of each teacher, and how far it is: in memory only (decision of
 * 22/12/2026). After a restart the app finds no build and the teacher presses the button
 * again. Only ids are kept ({@link BuildProgress}): the timetables themselves are read from
 * the database when shown.
 *
 * <p>Read by request threads and written by build threads, so every method holds the board's
 * lock: they are all short, and the solver never runs while one is held. One entry per
 * teacher, replaced by the next press, so the board grows only with the number of teachers.
 */
@Component
class BuildBoard {

    /**
     * A piece of work and how far it is. The number tells one press from the next: work that
     * ends late never writes over the work the teacher started after it.
     */
    private record Entry(long work, BuildProgress progress) {
    }

    private final Map<Long, Entry> latestByTeacher = new HashMap<>();
    private long lastWork;

    /** The teacher's latest work, under way or ended. */
    synchronized Optional<BuildProgress> latest(Long teacherId) {
        return Optional.ofNullable(latestByTeacher.get(teacherId)).map(Entry::progress);
    }

    /**
     * Puts a new piece of work in the queue, unless one of the teacher's is still waiting or
     * running: a second press finds the first, not a second build.
     *
     * @return the number of the work if it was put in, and then the caller must run it; empty
     *         if the teacher's work is already under way
     */
    synchronized OptionalLong queue(Long teacherId, Kind kind) {
        Entry latest = latestByTeacher.get(teacherId);
        if (latest != null && latest.progress().underway()) {
            return OptionalLong.empty();
        }
        lastWork++;
        latestByTeacher.put(teacherId, new Entry(lastWork,
                BuildProgress.queued(kind, latest == null ? null : latest.progress())));
        return OptionalLong.of(lastWork);
    }

    /** Moves the work on, if it is still the teacher's latest and has not ended. */
    synchronized void update(Long teacherId, long work, UnaryOperator<BuildProgress> next) {
        Entry latest = latestByTeacher.get(teacherId);
        if (latest != null && latest.work() == work && latest.progress().underway()) {
            latestByTeacher.put(teacherId, new Entry(work, next.apply(latest.progress())));
        }
    }
}
