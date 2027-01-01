package gr.skam.tutor.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.LockedLessonView;
import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.engine.Score;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.repository.LockedLessonRepository;
import gr.skam.tutor.repository.SavedTimetableRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the latest build in one read-only transaction, so that its timetables and names
 * agree ({@code REPEATABLE_READ}, as {@link SavedTimetableReader}). What the alternatives pay is
 * measured against the best as saved.
 */
@Component
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class SavedBuildReader implements SavedBuilds {

    private final SavedTimetableRepository timetables;
    private final LockedLessonRepository locks;
    private final TeacherNames names;
    private final TodaysDataReader todaysData;

    SavedBuildReader(SavedTimetableRepository timetables, LockedLessonRepository locks,
            TeacherNames names, TodaysDataReader todaysData) {
        this.timetables = timetables;
        this.locks = locks;
        this.names = names;
        this.todaysData = todaysData;
    }

    @Override
    public Optional<TimetableChoices> latest(Long teacherId, Optional<Long> bestId,
            List<BuildProgress.SetAside> setAside) {
        return timetables.findFirstByTeacherIdAndAlternativeOfIsNullOrderByIdDesc(teacherId)
                .filter(best -> bestId.map(best.getId()::equals).orElse(true))
                .map(best -> choices(teacherId, best, setAside));
    }

    private TimetableChoices choices(Long teacherId, SavedTimetable best,
            List<BuildProgress.SetAside> setAside) {
        NameBook book = names.of(teacherId);
        TodaysData today = todaysData.of(teacherId);
        Score bestScore = SavedSchedules.score(best);
        List<Alternative> alternatives = timetables
                .findByTeacherIdAndAlternativeOfOrderById(teacherId, best.getId()).stream()
                .map(other -> new Alternative(SavedTimetableReader.timetable(other, book, today),
                        Trades.pays(bestScore, SavedSchedules.score(other))))
                .sorted(Trades.CHEAPEST_FIRST)
                .toList();
        return new TimetableChoices(SavedTimetableReader.timetable(best, book, today),
                alternatives,
                setAsideLocks(teacherId, book, setAside),
                best.adjustmentsChangedSince());
    }

    /**
     * As the locks are now: one the teacher removed since the build is left out, and so is
     * its id among the conflicts of the others.
     */
    private List<SetAsideLock> setAsideLocks(Long teacherId, NameBook book,
            List<BuildProgress.SetAside> setAside) {
        Map<Long, LockedLessonView> locksById = AdjustmentViews
                .locks(book, locks.findByTeacherIdOrderById(teacherId)).stream()
                .collect(Collectors.toMap(LockedLessonView::id, Function.identity()));
        return setAside.stream()
                .filter(lock -> locksById.containsKey(lock.lockId()))
                .map(lock -> new SetAsideLock(locksById.get(lock.lockId()), lock.reason(),
                        lock.conflictsWithLockIds().stream()
                                .filter(locksById::containsKey)
                                .toList()))
                .toList();
    }
}
