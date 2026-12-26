package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.IntervalVar;
import com.google.ortools.sat.LinearExpr;

/**
 * The variables of one teacher's week and the rules every timetable obeys, added to a CP-SAT
 * model. The costs live in {@link TimetableCosts}, reading the answer in
 * {@link TimetableReader}.
 *
 * <p>Every candidate lesson becomes an {@link Option} with two kinds of yes/no variables:
 * {@code happens} (the lesson takes place) and one seat per fitting student (the student
 * sits in it). The rules:
 * <ol>
 *   <li>A lesson that happens has exactly as many students as its size; one that does not
 *       happen has none.</li>
 *   <li>A group lesson has at least one student from the host region, the host.</li>
 *   <li>The teacher gives one lesson at a time (no two lessons that happen overlap).</li>
 *   <li>A student gets at most the lessons a week they asked for in a subject, and at most
 *       one of them a day.</li>
 * </ol>
 * Offered hours, preferences, cohorts and wishes to be alone are already built into the
 * candidates. A student cannot be in two lessons at once because the teacher cannot.
 *
 * <p>Students are handled in ascending id order, so the order in which the problem lists them
 * cannot change the model or the solver's search. Not thread-safe; one model per call of
 * {@link CpSatScheduler#schedule}.
 */
final class TimetableModel {

    /**
     * A candidate lesson and its variables.
     *
     * @param candidate the lesson
     * @param happens whether it takes place
     * @param seats one variable per fitting student, by student id in ascending order
     */
    record Option(Candidate candidate, BoolVar happens, Map<Long, BoolVar> seats) {

        Option {
            seats = Collections.unmodifiableMap(new LinkedHashMap<>(seats));
        }
    }

    private final CpModel model;
    private final List<Learner> sortedLearners;
    private final Map<Long, Learner> learnersById;
    private final List<Option> lessonOptions = new ArrayList<>();
    // The options each student fits, so a student's seats are found without a full scan.
    private final Map<Long, List<Option>> optionsByLearner = new HashMap<>();

    /**
     * Adds the variables and rules to the model.
     *
     * @param candidates the lessons that could take place, from {@link LessonOptions}
     */
    TimetableModel(ScheduleProblem problem, List<Candidate> candidates, CpModel model) {
        this.model = model;
        this.sortedLearners = problem.learners().stream()
                .sorted(Comparator.comparingLong(Learner::id))
                .toList();
        this.learnersById = sortedLearners.stream()
                .collect(Collectors.toMap(Learner::id, Function.identity()));
        addLessons(candidates);
        limitLessonsPerStudent();
    }

    /** The students, in ascending id order. */
    List<Learner> learners() {
        return sortedLearners;
    }

    /** The student with this id; it must be one of the problem's students. */
    Learner learner(long id) {
        return Optional.ofNullable(learnersById.get(id))
                .orElseThrow(() -> new IllegalArgumentException("Unknown student " + id));
    }

    /** Every candidate lesson with its variables, in the generator's order. */
    List<Option> options() {
        return Collections.unmodifiableList(lessonOptions);
    }

    /** Every seat a student could take in lessons of a subject. */
    List<BoolVar> seatsOf(long learnerId, long subjectId) {
        return optionsByLearner.getOrDefault(learnerId, List.of()).stream()
                .filter(option -> option.candidate().subjectId() == subjectId)
                .map(option -> option.seats().get(learnerId))
                .toList();
    }

    /** Suggests the solver's current answer as the starting point of the next solve. */
    void hintFrom(CpSolver solver) {
        model.clearHints();
        for (Option option : lessonOptions) {
            model.addHint(option.happens(), solver.booleanValue(option.happens()));
            option.seats().values().forEach(seat -> model.addHint(seat,
                    solver.booleanValue(seat)));
        }
    }

    // Rules 1, 2 and 3.
    private void addLessons(List<Candidate> candidates) {
        List<IntervalVar> busy = new ArrayList<>();
        // Sorted by slot, so the constraints go into the model in the same order every time.
        Map<Integer, List<BoolVar>> lessonsBySlot = new TreeMap<>();
        for (Candidate candidate : candidates) {
            busy.add(addLesson(lessonOptions.size(), candidate));
            BoolVar happens = lessonOptions.getLast().happens();
            for (int slot = candidate.startSlot(); slot < candidate.endSlot(); slot++) {
                lessonsBySlot.computeIfAbsent(slot, key -> new ArrayList<>()).add(happens);
            }
        }
        model.addNoOverlap(busy);
        // The same rule once more, slot by slot: NoOverlap alone gives the solver a weak lower
        // bound on missing lessons, and it could not prove a 40-student week; with these it
        // proves it in a fraction of the work.
        lessonsBySlot.values().forEach(sameSlot -> model.addAtMostOne(
                sameSlot.toArray(BoolVar[]::new)));
    }

    /** Adds one candidate's variables and rules 1 and 2; returns when it keeps the teacher. */
    private IntervalVar addLesson(int index, Candidate candidate) {
        BoolVar lesson = model.newBoolVar("lesson" + index);
        Map<Long, BoolVar> seats = new LinkedHashMap<>();
        candidate.fittingLearnerIds().forEach(id -> seats.put(id,
                model.newBoolVar("lesson" + index + "_student" + id)));
        Option option = new Option(candidate, lesson, seats);
        lessonOptions.add(option);
        seats.keySet().forEach(id -> optionsByLearner
                .computeIfAbsent(id, learnerId -> new ArrayList<>()).add(option));

        model.addEquality(LinearExpr.sum(seats.values().toArray(BoolVar[]::new)),
                LinearExpr.term(lesson, candidate.groupSize()));
        if (candidate.groupSize() > 1) {
            BoolVar[] hosts = seats.entrySet().stream()
                    .filter(seat -> learner(seat.getKey()).regionId() == candidate.regionId())
                    .map(Map.Entry::getValue)
                    .toArray(BoolVar[]::new);
            model.addGreaterOrEqual(LinearExpr.sum(hosts), lesson);
        }
        return model.newOptionalFixedSizeIntervalVar(
                LinearExpr.constant(candidate.startSlot()),
                candidate.endSlot() - candidate.startSlot(), lesson, "busy" + index);
    }

    // Rule 4.
    private void limitLessonsPerStudent() {
        for (Learner learner : sortedLearners) {
            for (Course course : learner.courses()) {
                List<BoolVar> seats = seatsOf(learner.id(), course.subjectId());
                if (!seats.isEmpty()) {
                    model.addLessOrEqual(LinearExpr.sum(seats.toArray(BoolVar[]::new)),
                            course.lessonsPerWeek());
                }
                seatsByDay(learner.id(), course.subjectId()).values()
                        .forEach(sameDay -> model.addAtMostOne(
                                sameDay.toArray(BoolVar[]::new)));
            }
        }
    }

    private Map<DayOfWeek, List<BoolVar>> seatsByDay(long learnerId, long subjectId) {
        Map<DayOfWeek, List<BoolVar>> byDay = new LinkedHashMap<>();
        for (Option option : optionsByLearner.getOrDefault(learnerId, List.of())) {
            Candidate candidate = option.candidate();
            if (candidate.subjectId() == subjectId) {
                byDay.computeIfAbsent(candidate.day(), day -> new ArrayList<>())
                        .add(option.seats().get(learnerId));
            }
        }
        return byDay;
    }
}
