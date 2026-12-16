package gr.skam.tutor.service;

import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.entity.ActiveTimetable;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.ActiveTimetableRepository;
import gr.skam.tutor.repository.SavedTimetableRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultTimetableService implements TimetableService {

    private final TeacherRepository teachers;
    private final SavedTimetableRepository timetables;
    private final ActiveTimetableRepository choices;
    private final SavedTimetableReader reader;

    DefaultTimetableService(TeacherRepository teachers, SavedTimetableRepository timetables,
            ActiveTimetableRepository choices, SavedTimetableReader reader) {
        this.teachers = teachers;
        this.timetables = timetables;
        this.choices = choices;
        this.reader = reader;
    }

    @Override
    public void activate(Long teacherId, Long timetableId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(timetableId, "timetableId");
        // Waits for a build of the same teacher to finish (it deletes drafts), and keeps two
        // first choices at once from both inserting.
        teachers.lockById(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("teacher " + teacherId));
        if (!timetables.existsByIdAndTeacherId(timetableId, teacherId)) {
            throw new ResourceNotFoundException("timetable " + timetableId);
        }
        choices.findById(teacherId).ifPresentOrElse(
                choice -> choice.switchTo(timetableId),
                () -> choices.save(new ActiveTimetable(teacherId, timetableId)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Timetable> active(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return choices.findById(teacherId)
                .flatMap(choice -> reader.read(teacherId, choice.getTimetableId()));
    }
}
