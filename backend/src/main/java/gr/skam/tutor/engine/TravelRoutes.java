package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CircuitConstraint;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;
import com.google.ortools.sat.Literal;

/**
 * The teacher's route through each day: which stop comes right after which, the rule that
 * the trip between them fits in the gap, and the minutes spent travelling.
 *
 * <p>A stop is a candidate lesson, skipped when it does not happen, or a window of the
 * tutoring school's hours, never skipped. One CP-SAT circuit per day ({@code AddCircuit}). Its
 * nodes are the teacher's home (node 0) and the day's stops; an arc {@code a -> b} that is
 * true means "b comes right after a". The circuit rule makes the true arcs one round trip from
 * home through every stop that is not skipped. A lesson that does not happen is skipped with
 * its self-loop, whose literal is "not happens"; a school window has no self-loop, so the
 * route must pass through it. A day without stops is the home's self-loop.
 *
 * <p>An arc {@code a -> b} between stops exists only if {@code b} starts at or after
 * {@code a} ends plus the trip between their regions. So the round trip runs forward in time,
 * its order is the order of the stops, and two stops with too short a gap for the trip can
 * never be consecutive: the travel rule needs no constraint of its own, and it holds between a
 * lesson and the school as between two lessons. Trips from and to home cost nothing: the
 * teacher's home is not stored.
 *
 * <p>School windows join only the days that have candidate lessons; on other days the route
 * through them alone costs nothing and changes nothing. Arcs exist only between stops that
 * could follow each other; with starts on the hour and half hour, a crowded day of about 130
 * candidates has a few thousand.
 */
final class TravelRoutes {

    private static final int HOME = 0;

    /**
     * A place on the route.
     *
     * @param skipped true when the route leaves the stop out; empty for a stop never left out
     */
    private record Stop(int startSlot, int endSlot, long regionId, Optional<Literal> skipped) {
    }

    private final CpModel model;
    private final List<BoolVar> arcs = new ArrayList<>();
    private final LinearExpr weekMinutes;

    TravelRoutes(CpModel model, TimetableModel timetable, ScheduleProblem problem) {
        this.model = model;
        Map<DayOfWeek, List<Stop>> stopsByDay = new TreeMap<>();
        timetable.options().forEach(option -> {
            Candidate lesson = option.candidate();
            stopsByDay.computeIfAbsent(lesson.day(), day -> new ArrayList<>())
                    .add(new Stop(lesson.startSlot(), lesson.endSlot(), lesson.regionId(),
                            Optional.of(option.happens().not())));
        });
        problem.school().ifPresent(school -> school.hours().forEach(window -> {
            List<Stop> sameDay = stopsByDay.get(window.day());
            if (sameDay != null) {
                sameDay.add(new Stop(window.startSlot(), window.endSlot(), school.regionId(),
                        Optional.empty()));
            }
        }));
        LinearExprBuilder minutes = LinearExpr.newBuilder();
        stopsByDay.forEach((day, stops) -> addDay(day, stops, problem.travel(), minutes));
        this.weekMinutes = minutes.build();
    }

    /** The minutes the teacher travels between stops in the week. */
    LinearExpr travelMinutes() {
        return weekMinutes;
    }

    /** Suggests the solver's current route as the starting point of the next solve. */
    void hintFrom(CpSolver solver) {
        arcs.forEach(arc -> model.addHint(arc, solver.booleanValue(arc)));
    }

    private void addDay(DayOfWeek day, List<Stop> stops, TravelMatrix travel,
            LinearExprBuilder minutes) {
        CircuitConstraint circuit = model.addCircuit();
        circuit.addArc(HOME, HOME, newArc(day + "_free"));
        for (int a = 0; a < stops.size(); a++) {
            Stop from = stops.get(a);
            int node = a + 1;
            from.skipped().ifPresent(skip -> circuit.addArc(node, node, skip));
            circuit.addArc(HOME, node, newArc(day + "_first" + node));
            circuit.addArc(node, HOME, newArc(day + "_last" + node));
            for (int b = 0; b < stops.size(); b++) {
                Stop next = stops.get(b);
                int trip = travel.minutes(from.regionId(), next.regionId());
                if (fitsAfter(from, next, trip)) {
                    BoolVar arc = newArc(day + "_" + node + "_" + (b + 1));
                    circuit.addArc(node, b + 1, arc);
                    minutes.addTerm(arc, trip);
                }
            }
        }
    }

    private BoolVar newArc(String name) {
        BoolVar arc = model.newBoolVar(name);
        arcs.add(arc);
        return arc;
    }

    /** Whether {@code next} starts late enough after {@code first} for the trip between them. */
    private static boolean fitsAfter(Stop first, Stop next, int tripMinutes) {
        int gapMinutes = (next.startSlot() - first.endSlot()) * WeekWindow.SLOT_MINUTES;
        return gapMinutes >= tripMinutes;
    }
}
