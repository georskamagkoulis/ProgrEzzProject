package gr.skam.tutor.engine;

import java.util.List;

import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;

/**
 * The four costs of a rearranged week, as {@link TimetableCosts} for a build: the lessons to
 * be made up left without a time, the minutes the teacher waits between stops, the students
 * of the other lessons that move, and the travel minutes.
 */
final class WeekCosts {

    private final LinearExpr missingMakeUps;
    private final LinearExpr idleMinutes;
    private final LinearExpr studentsMoved;
    private final LinearExpr travelMinutes;

    WeekCosts(List<WeekModel.Entry> entries, TravelRoutes routes) {
        LinearExprBuilder missing = LinearExpr.newBuilder();
        LinearExprBuilder moved = LinearExpr.newBuilder();
        for (WeekModel.Entry entry : entries) {
            if (entry.makeUp()) {
                missing.add(1);
                entry.options().forEach(option -> missing.addTerm(option.chosen(), -1));
            } else {
                entry.options().stream()
                        .filter(option -> !option.own())
                        .forEach(option -> moved.addTerm(option.chosen(),
                                entry.lesson().seats().size()));
            }
        }
        this.missingMakeUps = missing.build();
        this.idleMinutes = routes.idleMinutes();
        this.studentsMoved = moved.build();
        this.travelMinutes = routes.travelMinutes();
    }

    /** The costs, in the order of the weights. */
    List<LinearExpr> levels() {
        return List.of(missingMakeUps, idleMinutes, studentsMoved, travelMinutes);
    }

    /** The costs of the solver's current answer. */
    WeekScore scoreFrom(CpSolver solver) {
        return new WeekScore(solver.value(missingMakeUps), solver.value(idleMinutes),
                solver.value(studentsMoved), solver.value(travelMinutes));
    }
}
