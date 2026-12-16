package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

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
     * @return lessons in week order; missing lessons by student id, then by subject id
     */
    static Schedule read(TimetableModel timetable, CpSolver solver, Score score,
            boolean provenBest) {
        List<PlacedLesson> lessons = new ArrayList<>();
        for (TimetableModel.Option option : timetable.options()) {
            if (solver.booleanValue(option.happens())) {
                lessons.add(lesson(timetable, option, solver));
            }
        }
        lessons.sort(WEEK_ORDER);
        return new Schedule(lessons, unplaced(timetable, solver), score, provenBest);
    }

    private static PlacedLesson lesson(TimetableModel timetable, TimetableModel.Option option,
            CpSolver solver) {
        Candidate candidate = option.candidate();
        List<Seat> taken = option.seats().entrySet().stream()
                .filter(seat -> solver.booleanValue(seat.getValue()))
                .map(seat -> new Seat(seat.getKey(),
                        candidate.rankFor(timetable.learner(seat.getKey()))))
                .toList();
        // The host is the first seated student of the host region; the model guarantees one.
        long host = taken.stream()
                .map(Seat::learnerId)
                .filter(id -> timetable.learner(id).regionId() == candidate.regionId())
                .findFirst()
                .orElseThrow();
        WeekWindow time = new WeekWindow(candidate.day(), candidate.start(), candidate.end());
        return new PlacedLesson(candidate.subjectId(), time, host, candidate.regionId(),
                taken);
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
