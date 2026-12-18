package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.Literal;

/**
 * The model of one week rearranged after cancellations: for each lesson, a variable per time
 * it may take (its own, and those of {@link WeekTimes}), and the rules and costs over them.
 *
 * <p>Exactly one time is chosen for each lesson; for a lesson made up, at most one, never its
 * own. Staying is always allowed, so the week as it stands, without the cancelled lessons, is
 * always an answer while it obeys the rules. The rules over the chosen times: at most one
 * lesson per slot (the teacher teaches them all), one lesson of a subject a day for a student,
 * and the routes of {@link TravelRoutes}, which also give the waiting and travel minutes.
 */
final class WeekModel {

    /** The lessons of the timetable in week order, the order they are read back in. */
    static final Comparator<PlacedLesson> WEEK_ORDER = Comparator
            .comparingInt((PlacedLesson lesson) -> lesson.time().startSlot())
            .thenComparingLong(PlacedLesson::subjectId);

    /**
     * One time a lesson may take this week.
     *
     * @param there the lesson at that time, each seat with its preference rank there
     * @param chosen true when the lesson takes this time
     * @param own whether it is the lesson's time in the timetable
     */
    record Option(PlacedLesson there, BoolVar chosen, boolean own) {

        int startSlot() {
            return there.time().startSlot();
        }

        int endSlot() {
            return there.time().endSlot();
        }
    }

    /** A lesson of the week, as in the timetable, and the times it may take. */
    record Entry(PlacedLesson lesson, boolean makeUp, List<Option> options) {

        Entry {
            options = List.copyOf(options);
        }
    }

    /** A student's lessons of a subject on a day, of which at most one takes place. */
    private record StudentSubjectDay(long learnerId, long subjectId, DayOfWeek day) {
    }

    private final CpModel model;
    private final List<Entry> lessonEntries = new ArrayList<>();
    private final TravelRoutes routes;
    private final WeekCosts weekCosts;

    WeekModel(CpModel model, WeekChange change) {
        this.model = model;
        WeekTimes times = new WeekTimes(change);
        change.timetable().stream().sorted(WEEK_ORDER).forEach(lesson -> {
            Optional<Cancellation> cancelled = change.cancellations().stream()
                    .filter(cancellation -> cancellation.lesson().equals(lesson))
                    .findFirst();
            // Every lesson takes part but one cancelled without a make-up, which simply goes.
            if (cancelled.map(Cancellation::makeUp).orElse(true)) {
                addEntry(lesson, cancelled.isPresent(), times);
            }
        });
        addNoOverlap();
        addOneLessonOfASubjectADay();
        this.routes = new TravelRoutes(model, visits(), change.week().school(),
                change.week().travel());
        this.weekCosts = new WeekCosts(lessonEntries, routes);
    }

    /** The lessons of the week and their times, in week order. */
    List<Entry> entries() {
        return List.copyOf(lessonEntries);
    }

    /** The costs of the week. */
    WeekCosts costs() {
        return weekCosts;
    }

    /** Suggests the week as it stands, the lessons made up left out, as the first answer. */
    void hintTheWeekAsItStands() {
        lessonEntries.forEach(entry -> entry.options().forEach(option -> model.addHint(
                option.chosen(), option.own())));
    }

    /** Suggests the solver's current answer as the starting point of the next solve. */
    void hintFrom(CpSolver solver) {
        model.clearHints();
        lessonEntries.forEach(entry -> entry.options().forEach(option -> model.addHint(
                option.chosen(), solver.booleanValue(option.chosen()))));
        routes.hintFrom(solver);
    }

    private void addEntry(PlacedLesson lesson, boolean makeUp, WeekTimes times) {
        List<Option> options = new ArrayList<>();
        // Named after the lesson and the time, to read the model when debugging.
        String name = "lesson" + lessonEntries.size() + "_at";
        if (!makeUp) {
            options.add(new Option(lesson, model.newBoolVar(name + lesson.time().startSlot()),
                    true));
        }
        times.otherTimes(lesson, makeUp).forEach(there -> options.add(new Option(there,
                model.newBoolVar(name + there.time().startSlot()), false)));
        List<Literal> chosen = options.stream().map(option -> (Literal) option.chosen())
                .toList();
        if (makeUp) {
            model.addAtMostOne(chosen);
        } else {
            model.addExactlyOne(chosen);
        }
        lessonEntries.add(new Entry(lesson, makeUp, options));
    }

    private void addNoOverlap() {
        Map<Integer, List<Literal>> bySlot = new TreeMap<>();
        lessonEntries.forEach(entry -> entry.options().forEach(option -> {
            for (int slot = option.startSlot(); slot < option.endSlot(); slot++) {
                bySlot.computeIfAbsent(slot, key -> new ArrayList<>()).add(option.chosen());
            }
        }));
        bySlot.values().stream()
                .filter(covering -> covering.size() > 1)
                .forEach(model::addAtMostOne);
    }

    private void addOneLessonOfASubjectADay() {
        Map<StudentSubjectDay, List<Literal>> byDay = new TreeMap<>(Comparator
                .comparingLong(StudentSubjectDay::learnerId)
                .thenComparingLong(StudentSubjectDay::subjectId)
                .thenComparing(StudentSubjectDay::day));
        lessonEntries.forEach(entry -> entry.options().forEach(option -> entry.lesson().seats()
                .forEach(seat -> byDay.computeIfAbsent(new StudentSubjectDay(
                        seat.learnerId(), entry.lesson().subjectId(),
                        WeekWindow.dayOf(option.startSlot())), key -> new ArrayList<>())
                        .add(option.chosen()))));
        // The options of one lesson are already at most one; this adds the other lessons.
        byDay.values().stream()
                .filter(sameDay -> sameDay.size() > 1)
                .forEach(model::addAtMostOne);
    }

    private List<TravelRoutes.Visit> visits() {
        List<TravelRoutes.Visit> visits = new ArrayList<>();
        lessonEntries.forEach(entry -> entry.options().forEach(option -> visits.add(
                new TravelRoutes.Visit(WeekWindow.dayOf(option.startSlot()),
                        option.startSlot(), option.endSlot(), entry.lesson().regionId(),
                        option.chosen()))));
        return visits;
    }
}
