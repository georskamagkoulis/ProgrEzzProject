package gr.skam.tutor.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.entity.BuildStamp;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.TimetablesChangedException;
import gr.skam.tutor.repository.SavedTimetableRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves the timetables the engine built as the teacher's drafts and reads them back, in short
 * transactions before and after the solver. A build is a best timetable and its alternatives;
 * the latest build is what the teacher was shown. The active timetable is never touched.
 */
@Component
@Transactional
class TimetableDrafts {

    private final SavedTimetableRepository timetables;
    private final TeacherRepository teachers;
    private final SavedTimetableReader reader;
    private final Clock clock;

    TimetableDrafts(SavedTimetableRepository timetables, TeacherRepository teachers,
            SavedTimetableReader reader, Clock clock) {
        this.timetables = timetables;
        this.teachers = teachers;
        this.reader = reader;
        this.clock = clock;
    }

    /**
     * The timetables of a build, in the engine's form, the best first.
     *
     * @param ids their ids, in the same order
     * @param schedules the timetables, minus what deletions took out of them
     * @param next the stamp of one more alternative: read now, with the adjustments version the
     *             build was made with
     */
    record Build(List<Long> ids, List<Schedule> schedules, BuildStamp next) {

        Build {
            ids = List.copyOf(ids);
            schedules = List.copyOf(schedules);
        }

        int adjustmentsVersion() {
            return next.adjustmentsVersion();
        }
    }

    /**
     * Deletes the teacher's drafts, saves a new build and returns it with names.
     *
     * <p>Locks the teacher's row first, so two builds of the same teacher (a double press of
     * the button), {@link #addAlternative} and {@link TimetableService#activate} run one after
     * the other: each build replaces the drafts of the one before, and reads its own drafts
     * back in the same transaction, before any other build can delete them.
     *
     * <p>Clears the persistence context (the bulk delete of the drafts): call it outside any
     * transaction, as {@link ScheduleService} does, or entities a caller loaded earlier would
     * no longer be saved.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param schedules the engine's timetables, the best first; not empty
     * @param stamp when the engine's input was read, and the adjustments version in it
     * @return the new drafts, in the order of {@code schedules}
     * @throws NullPointerException if an argument is {@code null}
     * @throws ResourceNotFoundException if the teacher was deleted while the solver ran
     * @throws DataIntegrityViolationException if a student or subject of a timetable was
     *         deleted while the solver ran; the transaction rolls back, so the earlier drafts
     *         stay as they were
     */
    List<Timetable> replaceDrafts(Long teacherId, List<Schedule> schedules,
            BuildStamp stamp) {
        Objects.requireNonNull(teacherId, "teacherId");
        lock(teacherId);
        timetables.deleteDrafts(teacherId);
        Teacher teacher = teachers.getReferenceById(teacherId);
        Long bestId = timetables.save(SavedSchedules.toSaved(teacher, stamp,
                schedules.getFirst(), null)).getId();
        List<Long> ids = new ArrayList<>(List.of(bestId));
        schedules.subList(1, schedules.size()).forEach(alternative -> ids.add(timetables
                .save(SavedSchedules.toSaved(teacher, stamp, alternative, bestId)).getId()));
        // Inserts now, inside this transaction: a refused row fails here, not at commit.
        timetables.flush();
        return ids.stream()
                .map(id -> readBack(teacherId, id))
                .toList();
    }

    /**
     * The teacher's latest build, for the engine to build one more alternative.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the build, the best timetable first
     * @throws ResourceNotFoundException if the teacher never built a timetable
     * @throws TimetablesChangedException if a deletion took lessons out of the best timetable:
     *         an alternative of it would be compared with a week that no longer exists
     */
    @Transactional(readOnly = true)
    Build latestBuild(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        List<SavedTimetable> build = savedBuild(teacherId);
        requireWholeBest(build);
        return new Build(build.stream().map(SavedTimetable::getId).toList(),
                build.stream().map(SavedSchedules::toEngine).toList(),
                new BuildStamp(clock.instant(), build.getFirst().getAdjustmentsVersion(),
                        Teachers.require(teachers, teacherId).getAnswersVersion()));
    }

    /**
     * Adds one more alternative to the build it was made for, and returns it with names. Locks
     * the teacher's row first, like {@link #replaceDrafts}.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param build the build the alternative differs from, as {@link #latestBuild} gave it
     * @param alternative the engine's alternative
     * @return the new draft
     * @throws NullPointerException if an argument is {@code null}
     * @throws ResourceNotFoundException if the teacher, or every timetable, is gone
     * @throws TimetablesChangedException if a deletion took lessons out of the best timetable,
     *         or the latest build is no longer {@code build}: a new
     *         build replaced it, or another request added an alternative first, while the
     *         solver ran; or the teacher's locks, forbidden times or wishes changed; nothing is
     *         saved
     * @throws DataIntegrityViolationException if a student or subject of the timetable was
     *         deleted while the solver ran; nothing is saved
     */
    Timetable addAlternative(Long teacherId, Build build, Schedule alternative) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(build, "build");
        Objects.requireNonNull(alternative, "alternative");
        Teacher teacher = lock(teacherId);
        List<SavedTimetable> latest = savedBuild(teacherId);
        if (!latest.stream().map(SavedTimetable::getId).toList().equals(build.ids())) {
            throw new TimetablesChangedException("the latest build changed");
        }
        if (teacher.getAdjustmentsVersion() != build.adjustmentsVersion()) {
            throw new TimetablesChangedException("the locks, forbidden times or wishes changed");
        }
        // Again, after the lock: a deletion may have come after latestBuild read the build.
        requireWholeBest(latest);
        Long id = timetables.save(SavedSchedules.toSaved(teacher,
                build.next(), alternative, build.ids().getFirst())).getId();
        timetables.flush();
        return readBack(teacherId, id);
    }

    /** The latest build, the best first. */
    private List<SavedTimetable> savedBuild(Long teacherId) {
        SavedTimetable best = timetables
                .findFirstByTeacherIdAndAlternativeOfIsNullOrderByIdDesc(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("timetable of " + teacherId));
        List<SavedTimetable> build = new ArrayList<>(List.of(best));
        build.addAll(timetables.findByTeacherIdAndAlternativeOfOrderById(teacherId,
                best.getId()));
        return build;
    }

    private static void requireWholeBest(List<SavedTimetable> build) {
        if (build.getFirst().needsRebuild()) {
            throw new TimetablesChangedException("the best timetable lost lessons");
        }
    }

    private Teacher lock(Long teacherId) {
        return Teachers.lock(teachers, teacherId);
    }

    private Timetable readBack(Long teacherId, Long id) {
        return reader.read(teacherId, id)
                .orElseThrow(() -> new IllegalStateException("Draft " + id + " not found"));
    }
}
