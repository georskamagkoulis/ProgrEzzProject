package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.Trade;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.engine.Scheduler;
import gr.skam.tutor.engine.Score;
import gr.skam.tutor.exception.TimetablesChangedException;
import org.springframework.stereotype.Service;

/**
 * Reads, solves, then saves and reads back, in that order.
 *
 * <p>Deliberately not {@code @Transactional}: the solver may run for many seconds, and a
 * transaction around it would hold a database connection all that time, so a few teachers
 * pressing the button at once could use up the pool. Reading ({@link ScheduleInputReader},
 * {@link TimetableDrafts#latestBuild}) and saving with reading back ({@link TimetableDrafts}) are
 * short transactions of their own beans.
 */
@Service
class DefaultScheduleService implements ScheduleService {

    // How many alternatives the button gives; more only when the teacher asks (decision Μ).
    private static final int ALTERNATIVES_SHOWN = 2;

    // Visible for testing.
    /** Alternatives cheapest first, weight by weight in the engine's order. */
    static final Comparator<Alternative> CHEAPEST_FIRST = Comparator
            .comparingInt((Alternative alternative) -> alternative.pays().lessonsAlone())
            .thenComparingInt(alternative -> alternative.pays().preferenceSteps())
            .thenComparingInt(alternative -> alternative.pays().travelMinutes());

    private final ScheduleInputReader reader;
    private final Scheduler scheduler;
    private final TimetableDrafts drafts;

    DefaultScheduleService(ScheduleInputReader reader, Scheduler scheduler,
            TimetableDrafts drafts) {
        this.reader = reader;
        this.scheduler = scheduler;
        this.drafts = drafts;
    }

    @Override
    public TimetableChoices generate(Long teacherId) {
        ScheduleInputReader.Input input = reader.read(teacherId);
        ScheduleProblem problem = input.problem();
        List<Schedule> built = new ArrayList<>(List.of(scheduler.schedule(problem)));
        for (int i = 0; i < ALTERNATIVES_SHOWN; i++) {
            Optional<Schedule> alternative = scheduler.alternative(problem, built);
            if (alternative.isEmpty()) {
                // None differs enough, or the work ran out: the next one, which must differ from
                // even more timetables, would most likely find none either.
                break;
            }
            built.add(alternative.get());
        }
        List<Timetable> saved = drafts.replaceDrafts(teacherId, built,
                input.adjustmentsVersion());
        Score best = built.getFirst().score();
        List<Alternative> alternatives = IntStream.range(1, built.size())
                .mapToObj(i -> new Alternative(saved.get(i), pays(best, built.get(i).score())))
                .sorted(CHEAPEST_FIRST)
                .toList();
        return new TimetableChoices(saved.getFirst(), alternatives);
    }

    @Override
    public Optional<Alternative> another(Long teacherId) {
        TimetableDrafts.Build build = drafts.latestBuild(teacherId);
        ScheduleInputReader.Input input = reader.read(teacherId);
        if (input.adjustmentsVersion() != build.adjustmentsVersion()) {
            // Before the solver, not only after it: no work for an answer that is refused.
            throw new TimetablesChangedException("the locks or forbidden times changed");
        }
        return scheduler.alternative(input.problem(), build.schedules())
                .map(alternative -> new Alternative(
                        drafts.addAlternative(teacherId, build, alternative),
                        pays(build.schedules().getFirst().score(), alternative.score())));
    }

    private static Trade pays(Score best, Score alternative) {
        return new Trade(
                Math.toIntExact(alternative.groupingCost() - best.groupingCost()),
                Math.toIntExact(alternative.preferenceCost() - best.preferenceCost()),
                Math.toIntExact(alternative.travelMinutes() - best.travelMinutes()));
    }
}
