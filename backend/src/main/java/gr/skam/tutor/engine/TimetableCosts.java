package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.List;

import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;

/**
 * The cost of a timetable under each weight, as linear expressions over the model's seats.
 *
 * <p>Each is a sum of seat variables times a number: a seat taken adds its number to the cost.
 * Placement is written the other way round, as lessons asked for minus seats taken, so that
 * every missing lesson costs and every placed one saves. Travel comes from {@link TravelRoutes},
 * and the teacher's wishes from {@link BrokenWishes}.
 */
final class TimetableCosts {

    /** How many times more a last-year student's missing lessons and later choices count. */
    static final long EXAM_YEAR_WEIGHT = 3;

    /** The cost of one lesson alone for a student who asked for a group. */
    static final long GROUP_ALONE_COST = 1;

    private final LinearExpr placement;
    private final LinearExpr grouping;
    private final LinearExpr preference;
    private final LinearExpr travel;
    private final LinearExpr brokenWishes;
    private final boolean anyWish;

    TimetableCosts(TimetableModel timetable, TravelRoutes routes, BrokenWishes wishes,
            boolean anyWish) {
        this.placement = placementOf(timetable);
        this.grouping = groupingOf(timetable);
        this.preference = preferenceOf(timetable);
        this.travel = routes.travelMinutes();
        this.brokenWishes = wishes.total();
        this.anyWish = anyWish;
    }

    /** The costs, most important weight first. */
    List<LinearExpr> levels() {
        List<LinearExpr> levels = new ArrayList<>(List.of(placement, grouping));
        // Without wishes there is nothing to minimize, and a solve to save.
        if (anyWish) {
            levels.add(brokenWishes);
        }
        levels.addAll(List.of(preference, travel));
        return levels;
    }

    /** The costs of the solver's current answer. */
    Score scoreFrom(CpSolver solver) {
        return new Score(solver.value(placement), solver.value(grouping),
                solver.value(preference), solver.value(travel), solver.value(brokenWishes));
    }

    /** Missing lessons, counted more for the last year of upper high school. */
    private static LinearExpr placementOf(TimetableModel timetable) {
        LinearExprBuilder cost = LinearExpr.newBuilder();
        for (Learner learner : timetable.learners()) {
            long weight = weightOf(learner);
            for (Course course : learner.courses()) {
                cost.add(weight * course.lessonsPerWeek());
                timetable.seatsOf(learner.id(), course.subjectId())
                        .forEach(seat -> cost.addTerm(seat, -weight));
            }
        }
        return cost.build();
    }

    /** Lessons alone of students who asked for a group. */
    private static LinearExpr groupingOf(TimetableModel timetable) {
        LinearExprBuilder cost = LinearExpr.newBuilder();
        for (TimetableModel.Option option : timetable.options()) {
            Candidate candidate = option.candidate();
            if (candidate.groupSize() == 1) {
                option.seats().forEach((id, seat) -> {
                    if (wantsGroup(timetable.learner(id), candidate.subjectId())) {
                        cost.addTerm(seat, GROUP_ALONE_COST);
                    }
                });
            }
        }
        return cost.build();
    }

    /** How far below each student's first choice their seats are. */
    private static LinearExpr preferenceOf(TimetableModel timetable) {
        LinearExprBuilder cost = LinearExpr.newBuilder();
        for (TimetableModel.Option option : timetable.options()) {
            option.seats().forEach((id, seat) -> {
                Learner learner = timetable.learner(id);
                int stepsBelowFirst = option.candidate().rankFor(learner) - 1;
                cost.addTerm(seat, stepsBelowFirst * weightOf(learner));
            });
        }
        return cost.build();
    }

    private static boolean wantsGroup(Learner learner, long subjectId) {
        return learner.course(subjectId)
                .map(course -> course.grouping() == GroupChoice.GROUP)
                .orElse(false);
    }

    /** The weight of a student's missing lessons and later choices. */
    static long weightOf(Learner learner) {
        return learner.examYear() ? EXAM_YEAR_WEIGHT : 1;
    }
}
