package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import gr.skam.tutor.dto.Alternative;
import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.engine.LessonLock;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.ScheduleProblem;
import gr.skam.tutor.engine.Scheduler;
import gr.skam.tutor.engine.Score;
import gr.skam.tutor.engine.Seat;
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
        return generate(teacherId, choices -> {
            // Nobody looks at the parts: the whole build is the answer.
        });
    }

    @Override
    public TimetableChoices generate(Long teacherId, Consumer<TimetableChoices> progress) {
        Objects.requireNonNull(progress, "progress");
        ScheduleInputReader.Input input = reader.read(teacherId);
        ScheduleProblem problem = input.problem();
        List<Schedule> built = new ArrayList<>(List.of(scheduler.schedule(problem)));
        List<Timetable> saved = new ArrayList<>(
                drafts.replaceDrafts(teacherId, built, input.stamp()));
        // Every timetable of the build is solved on the same problem, so all set aside the same
        // locks as the best.
        List<SetAsideLock> setAside = SetAsideLocks.of(built.getFirst().setAsideLocks(),
                input.locks());
        TimetableChoices choices = choices(saved, built, setAside);
        progress.accept(choices);
        while (built.size() <= ALTERNATIVES_SHOWN) {
            Optional<Schedule> alternative = scheduler.alternative(problem, built);
            // None differs enough, or the work ran out: the next one, which must differ from
            // even more timetables, would most likely find none either.
            if (alternative.isEmpty()) {
                break;
            }
            // Refused if the build changed since its best was saved: the teacher builds again.
            saved.add(drafts.addAlternative(teacherId,
                    new TimetableDrafts.Build(ids(saved), built, input.stamp()),
                    alternative.get()));
            built.add(alternative.get());
            choices = choices(saved, built, setAside);
            progress.accept(choices);
        }
        return choices;
    }

    private static List<Long> ids(List<Timetable> saved) {
        return saved.stream().map(Timetable::id).toList();
    }

    private static TimetableChoices choices(List<Timetable> saved, List<Schedule> built,
            List<SetAsideLock> setAside) {
        Score best = built.getFirst().score();
        List<Alternative> alternatives = IntStream.range(1, built.size())
                .mapToObj(i -> new Alternative(saved.get(i),
                        Trades.pays(best, built.get(i).score())))
                .sorted(Trades.CHEAPEST_FIRST)
                .toList();
        // As of the input this build read. A change while it was being solved shows once the
        // build is read from the database again (SavedBuilds), as the app always does.
        return new TimetableChoices(saved.getFirst(), alternatives, setAside, false);
    }

    @Override
    public Optional<Alternative> another(Long teacherId) {
        TimetableDrafts.Build build = drafts.latestBuild(teacherId);
        ScheduleInputReader.Input input = reader.read(teacherId);
        if (input.adjustmentsVersion() != build.adjustmentsVersion()) {
            // Before the solver, not only after it: no work for an answer that is refused.
            throw new TimetablesChangedException("the locks, forbidden times or wishes changed");
        }
        Schedule best = build.schedules().getFirst();
        Optional<Schedule> found = scheduler.alternative(input.problem(), build.schedules());
        found.ifPresent(alternative -> refuseIfALockOfTheBestIsSetAside(best, alternative));
        return found.map(alternative -> new Alternative(
                drafts.addAlternative(teacherId, build, alternative),
                Trades.pays(best.score(), alternative.score())));
    }

    /**
     * The build promised that all its timetables keep the same locks. A change of data since
     * (the week, the lesson lengths) can make a lock the best kept no longer fit: the
     * alternative then sets it aside, and only a new build can say so.
     */
    private static void refuseIfALockOfTheBestIsSetAside(Schedule best, Schedule alternative) {
        boolean broken = alternative.setAsideLocks().stream()
                .anyMatch(conflict -> keeps(best, conflict.lock()));
        if (broken) {
            throw new TimetablesChangedException("a lock of the build no longer fits");
        }
    }

    /** Whether the timetable has the locked lesson: subject, time, host and students. */
    private static boolean keeps(Schedule timetable, LessonLock lock) {
        PlacedLesson locked = lock.lesson();
        return timetable.lessons().stream().anyMatch(lesson -> lesson.subjectId()
                == locked.subjectId()
                && lesson.time().equals(locked.time())
                && lesson.hostLearnerId() == locked.hostLearnerId()
                && studentIds(lesson).equals(studentIds(locked)));
    }

    // Ids only: a saved seat has the rank of its preference, a locked one does not.
    private static List<Long> studentIds(PlacedLesson lesson) {
        return lesson.seats().stream().map(Seat::learnerId).sorted().toList();
    }

}
