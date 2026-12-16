package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.LinearExpr;

/**
 * The rule that makes an alternative timetable really different from the earlier ones: of
 * every earlier timetable, at least a quarter of the lessons, and at least three, must move.
 *
 * <p>A lesson of an earlier timetable stays only if every one of its students again has a
 * lesson of the same subject starting at the same time (the host, the partners or the length
 * may differ); otherwise it has moved. A timetable with fewer than three lessons must move all
 * of them. Students no longer in the problem are left out of the comparison, and a lesson with
 * none of its students left is not counted at all.
 */
final class DifferentLessons {

    /** The fewest lessons of an earlier timetable that must move. */
    private static final int MIN_MOVED_LESSONS = 3;

    /** At least one lesson in this many of an earlier timetable must move. */
    private static final int MOVED_SHARE = 4;

    private final CpModel model;
    // A student's seats in lessons of a subject starting at one slot; at most one is taken,
    // since a student has one lesson of a subject a day. Only students of the problem appear.
    private final Map<SeatTime, List<BoolVar>> seatsByTime = new HashMap<>();

    private DifferentLessons(CpModel model, TimetableModel timetable) {
        this.model = model;
        for (TimetableModel.Option option : timetable.options()) {
            Candidate candidate = option.candidate();
            option.seats().forEach((id, seat) -> seatsByTime.computeIfAbsent(
                    new SeatTime(id, candidate.subjectId(), candidate.startSlot()),
                    key -> new ArrayList<>()).add(seat));
        }
    }

    /**
     * Adds the rule for every earlier timetable.
     *
     * @return {@code false}, adding nothing, if an earlier timetable has no lesson that could
     *         move, so no alternative can differ from it
     */
    static boolean addTo(CpModel model, TimetableModel timetable, List<Schedule> earlier) {
        Set<Long> known = timetable.learners().stream()
                .map(Learner::id)
                .collect(Collectors.toUnmodifiableSet());
        List<List<PlacedLesson>> compared = earlier.stream()
                .map(schedule -> schedule.lessons().stream()
                        .filter(lesson -> lesson.seats().stream()
                                .anyMatch(seat -> known.contains(seat.learnerId())))
                        .toList())
                .toList();
        if (compared.stream().anyMatch(List::isEmpty)) {
            return false;
        }
        DifferentLessons rule = new DifferentLessons(model, timetable);
        compared.forEach(lessons -> rule.addFor(lessons, known));
        return true;
    }

    // Visible for testing.
    /** How many of this many lessons must move. */
    static int mustMove(int lessons) {
        int quarter = (lessons + MOVED_SHARE - 1) / MOVED_SHARE;
        return Math.min(lessons, Math.max(MIN_MOVED_LESSONS, quarter));
    }

    private void addFor(List<PlacedLesson> lessons, Set<Long> known) {
        List<BoolVar> stays = new ArrayList<>();
        for (PlacedLesson lesson : lessons) {
            stays.add(staysVariable(lesson, known));
        }
        model.addLessOrEqual(LinearExpr.sum(stays.toArray(BoolVar[]::new)),
                lessons.size() - mustMove(lessons.size()));
    }

    /** A variable that is 1 exactly when every known student of the lesson keeps its time. */
    private BoolVar staysVariable(PlacedLesson lesson, Set<Long> known) {
        BoolVar stays = model.newBoolVar("stays");
        List<LinearExpr> kept = lesson.seats().stream()
                .filter(seat -> known.contains(seat.learnerId()))
                .map(seat -> LinearExpr.sum(seatsByTime.getOrDefault(new SeatTime(
                        seat.learnerId(), lesson.subjectId(), lesson.time().startSlot()),
                        List.of()).toArray(BoolVar[]::new)))
                .toList();
        // Each kept seat is 0 or 1 (one lesson of a subject a day), so stays is their AND:
        // stays <= each of them, and stays >= their sum - (students - 1). Only the second is
        // needed for the rule, which bounds stays from above; the first makes it exact.
        kept.forEach(seat -> model.addLessOrEqual(stays, seat));
        LinearExpr allKept = LinearExpr.sum(kept.toArray(LinearExpr[]::new));
        model.addGreaterOrEqual(LinearExpr.newBuilder().add(stays).addTerm(allKept, -1)
                .build(), 1 - kept.size());
        return stays;
    }

    /** A student, a subject and the slot a lesson starts at. */
    private record SeatTime(long learnerId, long subjectId, int startSlot) {
    }
}
