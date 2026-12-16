package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CircuitConstraint;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;

/**
 * The teacher's route through each day: which lesson comes right after which, the rule that
 * the trip between them fits in the gap, and the minutes spent travelling.
 *
 * <p>One CP-SAT circuit per day ({@code AddCircuit}). Its nodes are the teacher's home (node 0)
 * and the day's candidate lessons; an arc {@code a -> b} that is true means "b comes right
 * after a". The circuit rule makes the true arcs one round trip from home through every lesson
 * that happens. A lesson that does not happen is skipped with its self-loop, whose literal is
 * "not happens"; a day without lessons is the home's self-loop.
 *
 * <p>An arc {@code a -> b} between lessons exists only if {@code b} starts at or after {@code a}
 * ends plus the trip between their regions. So the round trip runs forward in time, its order
 * is the order of the lessons, and two lessons with too short a gap for the trip can never be
 * consecutive: the travel rule needs no constraint of its own. Trips from and to home cost
 * nothing: the teacher's home is not stored.
 *
 * <p>Arcs exist only between lessons that could follow each other; with starts on the hour and
 * half hour, a crowded day of about 130 candidates has a few thousand.
 */
final class TravelRoutes {

    private static final int HOME = 0;

    private final CpModel model;
    private final List<BoolVar> arcs = new ArrayList<>();
    private final LinearExpr weekMinutes;

    TravelRoutes(CpModel model, TimetableModel timetable, TravelMatrix travel) {
        this.model = model;
        Map<DayOfWeek, List<TimetableModel.Option>> optionsByDay = new TreeMap<>();
        timetable.options().forEach(option -> optionsByDay
                .computeIfAbsent(option.candidate().day(), day -> new ArrayList<>())
                .add(option));
        LinearExprBuilder minutes = LinearExpr.newBuilder();
        optionsByDay.forEach((day, options) -> addDay(day, options, travel, minutes));
        this.weekMinutes = minutes.build();
    }

    /** The minutes the teacher travels between lessons in the week. */
    LinearExpr travelMinutes() {
        return weekMinutes;
    }

    /** Suggests the solver's current route as the starting point of the next solve. */
    void hintFrom(CpSolver solver) {
        arcs.forEach(arc -> model.addHint(arc, solver.booleanValue(arc)));
    }

    private void addDay(DayOfWeek day, List<TimetableModel.Option> options,
            TravelMatrix travel, LinearExprBuilder minutes) {
        CircuitConstraint circuit = model.addCircuit();
        circuit.addArc(HOME, HOME, newArc(day + "_free"));
        for (int a = 0; a < options.size(); a++) {
            TimetableModel.Option from = options.get(a);
            int node = a + 1;
            circuit.addArc(node, node, from.happens().not());
            circuit.addArc(HOME, node, newArc(day + "_first" + node));
            circuit.addArc(node, HOME, newArc(day + "_last" + node));
            for (int b = 0; b < options.size(); b++) {
                Candidate first = from.candidate();
                Candidate next = options.get(b).candidate();
                int trip = travel.minutes(first.regionId(), next.regionId());
                if (fitsAfter(first, next, trip)) {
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
    private static boolean fitsAfter(Candidate first, Candidate next, int tripMinutes) {
        int gapMinutes = (next.startSlot() - first.endSlot()) * WeekWindow.SLOT_MINUTES;
        return gapMinutes >= tripMinutes;
    }
}
