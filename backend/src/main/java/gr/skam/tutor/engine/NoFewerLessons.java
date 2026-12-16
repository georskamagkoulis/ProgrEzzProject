package gr.skam.tutor.engine;

import java.util.HashMap;
import java.util.Map;

import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;

/**
 * The rule that an alternative never places fewer lessons than the best timetable: no fewer
 * lessons in all (counting a lesson once per student in it), and no fewer when a lesson of the
 * last year of upper high school counts three times.
 *
 * <p>Both are needed. The weighted count alone would let one exam-year lesson take the place
 * of three other lessons; the plain count alone would let three other lessons take the place
 * of an exam-year one.
 *
 * <p>The best timetable is counted on the problem as it is now, not by its saved score: seats
 * of students who left, of subjects a student no longer takes, and beyond a student's lessons
 * per week are not counted, and new students count as missing in both timetables.
 */
final class NoFewerLessons {

    private NoFewerLessons() {
        // Static helper only.
    }

    /** Adds both counts, at least as high as in {@code best}. */
    static void addTo(CpModel model, TimetableModel timetable, Schedule best) {
        Map<StudentSubject, Long> placedInBest = placedIn(best);
        LinearExprBuilder seats = LinearExpr.newBuilder();
        LinearExprBuilder weighted = LinearExpr.newBuilder();
        long bestSeats = 0;
        long bestWeighted = 0;
        for (Learner learner : timetable.learners()) {
            long weight = TimetableCosts.weightOf(learner);
            for (Course course : learner.courses()) {
                for (BoolVar seat : timetable.seatsOf(learner.id(), course.subjectId())) {
                    seats.add(seat);
                    weighted.addTerm(seat, weight);
                }
                long placed = Math.min(course.lessonsPerWeek(), placedInBest.getOrDefault(
                        new StudentSubject(learner.id(), course.subjectId()), 0L));
                bestSeats += placed;
                bestWeighted += placed * weight;
            }
        }
        model.addGreaterOrEqual(seats.build(), bestSeats);
        model.addGreaterOrEqual(weighted.build(), bestWeighted);
    }

    /** How many lessons of each subject each student has in the timetable. */
    private static Map<StudentSubject, Long> placedIn(Schedule schedule) {
        Map<StudentSubject, Long> placed = new HashMap<>();
        for (PlacedLesson lesson : schedule.lessons()) {
            lesson.seats().forEach(seat -> placed.merge(
                    new StudentSubject(seat.learnerId(), lesson.subjectId()), 1L, Long::sum));
        }
        return placed;
    }

    /** A student and a subject they take. */
    private record StudentSubject(long learnerId, long subjectId) {
    }
}
