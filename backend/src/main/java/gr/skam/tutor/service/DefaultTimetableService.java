package gr.skam.tutor.service;

import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.entity.ActiveTimetable;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.exception.RebuildNeededException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.ActiveTimetableRepository;
import gr.skam.tutor.repository.SavedTimetableRepository;
import gr.skam.tutor.repository.TeacherRepository;
import gr.skam.tutor.repository.WeekLessonChangeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultTimetableService implements TimetableService {

    private final TeacherRepository teachers;
    private final SavedTimetableRepository timetables;
    private final ActiveTimetableRepository choices;
    private final SavedTimetableReader reader;
    private final WeekLessonChangeRepository changes;

    DefaultTimetableService(TeacherRepository teachers, SavedTimetableRepository timetables,
            ActiveTimetableRepository choices, SavedTimetableReader reader,
            WeekLessonChangeRepository changes) {
        this.teachers = teachers;
        this.timetables = timetables;
        this.choices = choices;
        this.reader = reader;
        this.changes = changes;
    }

    // In the class, not a default method of the interface: called through the proxy, it runs
    // in this class's transaction, and the call below stays inside it.
    @Override
    public void activate(Long teacherId, Long timetableId) {
        activate(teacherId, timetableId, false);
    }

    @Override
    public void activate(Long teacherId, Long timetableId, boolean rebuildAccepted) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(timetableId, "timetableId");
        // Waits for a build of the same teacher to finish (it deletes drafts), and keeps two
        // first choices at once from both inserting.
        Teachers.lock(teachers, teacherId);
        SavedTimetable chosen = timetables.findByIdAndTeacherId(timetableId, teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("timetable " + timetableId));
        Optional<ActiveTimetable> active = choices.findById(teacherId);
        boolean alreadyActive = active.map(ActiveTimetable::getTimetableId)
                .filter(timetableId::equals).isPresent();
        if (chosen.needsRebuild() && !rebuildAccepted && !alreadyActive) {
            throw new RebuildNeededException(timetableId);
        }
        active.ifPresentOrElse(
                choice -> switchTo(choice, timetableId),
                () -> choices.save(new ActiveTimetable(teacherId, timetableId)));
        // A region may have been removed while the solver ran, or before an old timetable came
        // back. A week of this one needs its travel times, which only a chosen region can have.
        timetables.restoreRegions(timetableId);
    }

    /** The changed weeks of the earlier timetable go: they would return if it were chosen again. */
    private void switchTo(ActiveTimetable choice, Long timetableId) {
        if (!choice.getTimetableId().equals(timetableId)) {
            changes.deleteByTimetable(choice.getTimetableId());
            choice.switchTo(timetableId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Timetable> active(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return choices.findById(teacherId)
                .flatMap(choice -> reader.read(teacherId, choice.getTimetableId()));
    }
}
