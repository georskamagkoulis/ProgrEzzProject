package gr.skam.tutor.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.LessonTime;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.SeenWeek;
import gr.skam.tutor.engine.Cancellation;
import gr.skam.tutor.engine.Rearrangement;
import gr.skam.tutor.engine.WeekChange;
import gr.skam.tutor.engine.WeekMoment;
import gr.skam.tutor.exception.WeekChangedException;
import gr.skam.tutor.service.ActiveWeekReader.ActiveLesson;
import gr.skam.tutor.service.ActiveWeekReader.ActiveWeek;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;

/**
 * Checks, reads, then solves. Not {@code @Transactional}, for the reason given in
 * {@link DefaultScheduleService}: reading is a short transaction of {@link ActiveWeekReader},
 * over before the solver starts, and so is saving, of {@link WeekChangeStore}, after it.
 */
@Service
class DefaultRearrangementService implements RearrangementService {

    private final ActiveWeekReader reader;
    private final RearrangerTurns turns;
    private final WeekChangeStore store;
    private final Validator validator;
    private final Clock clock;

    DefaultRearrangementService(ActiveWeekReader reader, RearrangerTurns turns,
            WeekChangeStore store, Validator validator, Clock clock) {
        this.reader = reader;
        this.turns = turns;
        this.store = store;
        this.validator = validator;
        this.clock = clock;
    }

    @Override
    public RearrangedWeek rearrange(Long teacherId, CancellationsInput input) {
        return propose(teacherId, read(teacherId, input), input);
    }

    @Override
    public void confirm(Long teacherId, CancellationsInput input, SeenWeek seen) {
        Objects.requireNonNull(seen, "seen");
        ActiveWeek active = read(teacherId, input);
        // Before the cancellations are checked: after a double press they would be refused one
        // by one, as if the teacher had asked for something wrong.
        requireSame(RearrangedWeeks.timesOf(active.lessons()), seen.before(), input);
        RearrangedWeek proposal = propose(teacherId, active, input);
        requireSame(timesOf(proposal), seen.after(), input);
        store.replace(teacherId, input.weekStart(), active,
                WeekChanges.of(active.week(), input, proposal));
    }

    private ActiveWeek read(Long teacherId, CancellationsInput input) {
        Objects.requireNonNull(teacherId, "teacherId");
        checkForm(input);
        return reader.read(teacherId, input.weekStart());
    }

    private RearrangedWeek propose(Long teacherId, ActiveWeek active,
            CancellationsInput input) {
        LocalDate weekStart = input.weekStart();
        // Read once, so that the check and the engine agree on what has begun.
        LocalDateTime now = LocalDateTime.now(clock);
        List<Cancellation> cancellations = WeekCancellations.toEngine(input, active.week(), now);
        Rearrangement week = turns.rearrange(teacherId, new WeekChange(
                active.problem(),
                active.lessons().stream().map(ActiveLesson::lesson).toList(),
                cancellations, active.makeupHours(), momentOf(weekStart, now)));
        return RearrangedWeeks.of(weekStart, week, active.lessons(), active.names());
    }

    private static void requireSame(List<LessonTime> now, List<LessonTime> seen,
            CancellationsInput input) {
        if (!new HashSet<>(now).equals(new HashSet<>(seen))) {
            throw new WeekChangedException(input.weekStart());
        }
    }

    private static List<LessonTime> timesOf(RearrangedWeek week) {
        return week.lessons().stream()
                .map(lesson -> new LessonTime(lesson.id(), lesson.day(), lesson.start(),
                        lesson.end()))
                .toList();
    }

    /** Everything that can be checked without the database. */
    private void checkForm(CancellationsInput input) {
        Problems problems = new Problems();
        // Missing parts are reported here, as REQUIRED; the other checks pass over them.
        problems.validate(validator, input);
        WeekDates.checkMonday(problems, input.weekStart());
        WeekCancellations.checkRepeats(problems, input);
        problems.throwIfAny();
    }

    /**
     * "Now" inside the week; empty for a week still to come. A past week never gets here: all
     * its lessons have begun, so none can be cancelled.
     */
    private static Optional<WeekMoment> momentOf(LocalDate weekStart, LocalDateTime now) {
        return now.toLocalDate().isBefore(weekStart)
                ? Optional.empty()
                : Optional.of(new WeekMoment(now.getDayOfWeek(), now.toLocalTime()));
    }
}
