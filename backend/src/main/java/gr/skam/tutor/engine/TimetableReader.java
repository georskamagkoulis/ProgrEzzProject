package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.google.ortools.sat.CpSolver;

/** Turns the solver's answer into a {@link Schedule}. */
final class TimetableReader {

    private static final Comparator<PlacedLesson> WEEK_ORDER = Comparator
            .comparingInt((PlacedLesson lesson) -> lesson.time().startSlot())
            .thenComparingLong(PlacedLesson::subjectId);

    private TimetableReader() {
        // Static helper only.
    }

    /**
     * Reads the lessons that happen and the lessons that are missing.
     *
     * @param locks the problem's locks, already checked: the kept ones, whose hosts are kept,
     *              and the ones set aside, which the timetable lists
     * @return lessons in week order; missing lessons by student id, then by subject id
     */
    static Schedule read(TimetableModel timetable, CpSolver solver, Score score,
            boolean provenBest, LockedLessons.Outcome locks) {
        List<PlacedLesson> lessons = new ArrayList<>();
        for (TimetableModel.Option option : timetable.options()) {
            if (solver.booleanValue(option.happens())) {
                lessons.add(lesson(timetable, option, solver, locks.kept()));
            }
        }
        lessons.sort(WEEK_ORDER);
        return new Schedule(lessons, unplaced(timetable, solver), score, provenBest,
                locks.setAside());
    }

    private static PlacedLesson lesson(TimetableModel timetable, TimetableModel.Option option,
            CpSolver solver, List<PlacedLesson> locked) {
        Candidate candidate = option.candidate();
        List<Seat> taken = option.seats().entrySet().stream()
                .filter(seat -> solver.booleanValue(seat.getValue()))
                .map(seat -> new Seat(seat.getKey(),
                        candidate.rankFor(timetable.learner(seat.getKey()))))
                .toList();
        long host = lockedHost(option, locked)
                .orElseGet(() -> firstOfRegion(timetable, candidate, taken));
        WeekWindow time = new WeekWindow(candidate.day(), candidate.start(), candidate.end());
        return new PlacedLesson(candidate.subjectId(), time, host, candidate.regionId(),
                taken);
    }

    /**
     * The host the teacher locked, if this is a kept locked lesson; only kept locks are given,
     * as one set aside may still match a candidate (its host moved away). A lock fixes its
     * candidate with exactly its students, and no other lesson may share its time, so the
     * candidate that is the same lesson as the lock is the lesson that happens. The host was
     * checked to be seated and to live in the region.
     */
    private static Optional<Long> lockedHost(TimetableModel.Option option,
            List<PlacedLesson> locked) {
        return locked.stream()
                .filter(lock -> SameLesson.is(option, lock))
                .map(PlacedLesson::hostLearnerId)
                .findFirst();
    }

    /** The first seated student of the host region; the model guarantees one. */
    private static long firstOfRegion(TimetableModel timetable, Candidate candidate,
            List<Seat> taken) {
        return taken.stream()
                .map(Seat::learnerId)
                .filter(id -> timetable.learner(id).regionId() == candidate.regionId())
                .findFirst()
                .orElseThrow();
    }

    private static List<UnplacedLesson> unplaced(TimetableModel timetable, CpSolver solver) {
        List<UnplacedLesson> missing = new ArrayList<>();
        for (Learner learner : timetable.learners()) {
            for (Course course : learner.courses()) {
                long placed = timetable.seatsOf(learner.id(), course.subjectId()).stream()
                        .filter(solver::booleanValue)
                        .count();
                int notPlaced = course.lessonsPerWeek() - (int) placed;
                if (notPlaced > 0) {
                    missing.add(new UnplacedLesson(learner.id(), course.subjectId(),
                            notPlaced));
                }
            }
        }
        missing.sort(Comparator.comparingLong(UnplacedLesson::learnerId)
                .thenComparingLong(UnplacedLesson::subjectId));
        return missing;
    }
}
