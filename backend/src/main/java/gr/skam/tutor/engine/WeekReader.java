package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.google.ortools.sat.CpSolver;

/** Turns the solver's answer for a week into a {@link Rearrangement}. */
final class WeekReader {

    private static final Comparator<LessonMove> BY_NEW_TIME = Comparator.comparing(
            LessonMove::to, Comparator.comparingInt(WeekWindow::startSlot));

    private WeekReader() {
        // Static helper only.
    }

    /**
     * Reads who changes and when.
     *
     * @param week the model the solver answered
     * @return the week, its lessons in week order and the moves by their new time
     */
    static Rearrangement read(WeekModel week, CpSolver solver, boolean provenBest) {
        List<PlacedLesson> lessons = new ArrayList<>();
        List<LessonMove> makeUps = new ArrayList<>();
        List<LessonMove> moves = new ArrayList<>();
        List<PlacedLesson> noMakeUp = new ArrayList<>();
        for (WeekModel.Entry entry : week.entries()) {
            Optional<WeekModel.Option> chosen = entry.options().stream()
                    .filter(option -> solver.booleanValue(option.chosen()))
                    .findFirst();
            if (chosen.isEmpty()) {
                noMakeUp.add(entry.lesson());
            } else {
                WeekModel.Option option = chosen.get();
                PlacedLesson atItsTime = option.there();
                lessons.add(atItsTime);
                if (entry.makeUp()) {
                    makeUps.add(new LessonMove(entry.lesson(), atItsTime.time()));
                } else if (!option.own()) {
                    moves.add(new LessonMove(entry.lesson(), atItsTime.time()));
                }
            }
        }
        lessons.sort(WeekModel.WEEK_ORDER);
        makeUps.sort(BY_NEW_TIME);
        moves.sort(BY_NEW_TIME);
        return new Rearrangement(lessons, makeUps, moves, noMakeUp,
                week.costs().scoreFrom(solver), provenBest);
    }
}
