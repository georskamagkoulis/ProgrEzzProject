package gr.skam.tutor.service;

import java.time.LocalDate;
import java.util.List;

import gr.skam.tutor.entity.WeekLessonChange;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.exception.WeekChangedException;
import gr.skam.tutor.repository.TeacherRepository;
import gr.skam.tutor.repository.WeekLessonChangeRepository;
import gr.skam.tutor.service.ActiveWeekReader.ActiveWeek;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Saves the changes of one week, in one short transaction after the solver has finished. */
@Component
@Transactional
class WeekChangeStore {

    private final TeacherRepository teachers;
    private final ActiveWeekReader reader;
    private final WeekLessonChangeRepository changes;

    WeekChangeStore(TeacherRepository teachers, ActiveWeekReader reader,
            WeekLessonChangeRepository changes) {
        this.teachers = teachers;
        this.reader = reader;
        this.changes = changes;
    }

    /**
     * Replaces all the changes of a week, if the week and the data are still the ones they were
     * worked out from: a time forbidden, or an hour given to the school, while the solver ran
     * refuses them. Takes the teacher's row lock before it looks, so of two presses at once
     * the second sees what the first saved, and an activation or an erasure comes wholly
     * before or after.
     *
     * @param teacherId the teacher
     * @param weekStart the Monday of the week
     * @param seen the week and the data as they were read before the solver ran
     * @param replacement every change of the week, the earlier ones that still hold included
     * @throws WeekChangedException if the week, the active timetable or the data of either is
     *         another one now
     * @throws ScheduleNotReadyException if data the week needs was deleted meanwhile
     */
    void replace(Long teacherId, LocalDate weekStart, ActiveWeek seen,
            List<WeekLessonChange> replacement) {
        Teachers.lock(teachers, teacherId);
        // Read committed, not the reader's repeatable read: this transaction began before the
        // wait for the lock, and must see what was committed during it.
        if (!reader.read(teacherId, weekStart).sameFor(seen)) {
            throw new WeekChangedException(weekStart);
        }
        changes.deleteWeek(weekStart, seen.week().stream().map(WeekLesson::id).toList());
        changes.saveAll(replacement);
        // Inserts now, inside this transaction: a refused row fails here, not at commit.
        changes.flush();
    }
}
