package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.List;

import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.IntVar;
import com.google.ortools.sat.LinearArgument;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;

/** How often a timetable breaks the teacher's wishes, as a cost over the model's lessons. */
final class BrokenWishes {

    private final CpModel model;
    private final LinearExpr sum;
    // For each "at most" wish, the lessons above it.
    private final List<IntVar> above = new ArrayList<>();

    BrokenWishes(CpModel model, TimetableModel timetable, List<TeacherWish> wishes) {
        this.model = model;
        LinearExprBuilder broken = LinearExpr.newBuilder();
        for (TeacherWish wish : wishes) {
            switch (wish) {
                case TeacherWish.RegionDays region -> timetable.options().stream()
                        .filter(option -> region.isBrokenBy(option.candidate()))
                        .forEach(option -> broken.add(option.happens()));
                case TeacherWish.AtMostOn most -> broken.add(lessonsAbove(most, timetable));
            }
        }
        this.sum = broken.build();
    }

    /** The number of times a wish is broken; 0 without wishes. */
    LinearExpr total() {
        return sum;
    }

    /** Suggests the solver's answer too, after {@link TimetableModel#hintFrom}. */
    void hintFrom(CpSolver solver) {
        above.forEach(count -> model.addHint(count, solver.value(count)));
    }

    /**
     * Exactly the lessons above the wish, not only at least as many: the count must be right
     * also while the solver is still minimizing a weight before this one.
     */
    private IntVar lessonsAbove(TeacherWish.AtMostOn wish, TimetableModel timetable) {
        LinearExprBuilder aboveTheWish = LinearExpr.newBuilder().add(-wish.lessons());
        long most = 0;
        for (TimetableModel.Option option : timetable.options()) {
            if (option.candidate().day() == wish.day()) {
                aboveTheWish.add(option.happens());
                most++;
            }
        }
        IntVar count = model.newIntVar(0, most, "above" + above.size());
        LinearArgument[] orNone = {aboveTheWish.build(), LinearExpr.constant(0)};
        model.addMaxEquality(count, orNone);
        above.add(count);
        return count;
    }
}
