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
 * the trip between them fits in the gap, the minutes spent travelling, and the minutes spent
 * waiting between two stops (the gap less the trip; never before the first stop of a day or
 * after the last).
 *
 * <p>A stop is a {@link Visit}, a lesson that may happen and is skipped when it does not (a
 * candidate of a build, or a time a lesson may take in a rearranged week), or a window of the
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

    /**
     * A lesson that may happen, as a stop of the route.
     *
     * @param day the lesson's day
     * @param startSlot its first slot
     * @param endSlot the slot just after it
     * @param regionId where it takes place
     * @param happens true when the lesson takes place at this time
     */
    record Visit(DayOfWeek day, int startSlot, int endSlot, long regionId, Literal happens) {
    }

    private final CpModel model;
    private final List<BoolVar> arcs = new ArrayList<>();
    private final LinearExpr weekMinutes;
    private final LinearExpr weekIdleMinutes;

    /**
     * Adds the routes of the week to the model.
     *
     * @param visits the lessons that may happen, each at one time
     * @param school the tutoring school, whose windows are stops never skipped
     * @param travel the trips between regions
     */
    TravelRoutes(CpModel model, List<Visit> visits, Optional<School> school,
            TravelMatrix travel) {
        this.model = model;
        Map<DayOfWeek, List<Stop>> stopsByDay = new TreeMap<>();
        visits.forEach(visit -> stopsByDay.computeIfAbsent(visit.day(),
                day -> new ArrayList<>()).add(new Stop(visit.startSlot(), visit.endSlot(),
                        visit.regionId(), Optional.of(visit.happens().not()))));
        school.ifPresent(found -> found.hours().forEach(window -> {
            List<Stop> sameDay = stopsByDay.get(window.day());
            if (sameDay != null) {
                sameDay.add(new Stop(window.startSlot(), window.endSlot(), found.regionId(),
                        Optional.empty()));
            }
        }));
        LinearExprBuilder minutes = LinearExpr.newBuilder();
        LinearExprBuilder idle = LinearExpr.newBuilder();
        stopsByDay.forEach((day, stops) -> addDay(day, stops, travel, minutes, idle));
        this.weekMinutes = minutes.build();
        this.weekIdleMinutes = idle.build();
    }

    /** The routes of a timetable's candidate lessons. */
    static TravelRoutes of(CpModel model, TimetableModel timetable, ScheduleProblem problem) {
        List<Visit> visits = timetable.options().stream()
                .map(option -> {
                    Candidate lesson = option.candidate();
                    return new Visit(lesson.day(), lesson.startSlot(), lesson.endSlot(),
                            lesson.regionId(), option.happens());
                })
                .toList();
        return new TravelRoutes(model, visits, problem.school(), problem.travel());
    }

    /** The minutes the teacher travels between stops in the week. */
    LinearExpr travelMinutes() {
        return weekMinutes;
    }

    /**
     * The minutes the teacher waits between two stops in a row of a day, after the trip
     * between them; the time before the first stop and after the last is not counted.
     */
    LinearExpr idleMinutes() {
        return weekIdleMinutes;
    }

    /** Suggests the solver's current route as the starting point of the next solve. */
    void hintFrom(CpSolver solver) {
        arcs.forEach(arc -> model.addHint(arc, solver.booleanValue(arc)));
    }

    private void addDay(DayOfWeek day, List<Stop> stops, TravelMatrix travel,
            LinearExprBuilder minutes, LinearExprBuilder idle) {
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
                    idle.addTerm(arc, gapMinutes(from, next) - trip);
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
        return gapMinutes(first, next) >= tripMinutes;
    }

    private static int gapMinutes(Stop first, Stop next) {
        return (next.startSlot() - first.endSlot()) * WeekWindow.SLOT_MINUTES;
    }
}
