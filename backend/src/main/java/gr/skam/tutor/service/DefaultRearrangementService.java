package gr.skam.tutor.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.engine.Cancellation;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Rearrangement;
import gr.skam.tutor.engine.Rearranger;
import gr.skam.tutor.engine.WeekChange;
import gr.skam.tutor.engine.WeekMoment;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.service.ActiveWeekReader.ActiveLesson;
import gr.skam.tutor.service.ActiveWeekReader.ActiveWeek;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;

/**
 * Checks, reads, then solves. Not {@code @Transactional}, for the reason given in
 * {@link DefaultScheduleService}: reading is a short transaction of {@link ActiveWeekReader},
 * over before the solver starts.
 */
@Service
class DefaultRearrangementService implements RearrangementService {

    private final ActiveWeekReader reader;
    private final Rearranger rearranger;
    private final Validator validator;
    private final Clock clock;

    DefaultRearrangementService(ActiveWeekReader reader, Rearranger rearranger,
            Validator validator, Clock clock) {
        this.reader = reader;
        this.rearranger = rearranger;
        this.validator = validator;
        this.clock = clock;
    }

    @Override
    public RearrangedWeek rearrange(Long teacherId, CancellationsInput input) {
        Objects.requireNonNull(teacherId, "teacherId");
        checkForm(input);
        LocalDate weekStart = input.weekStart();
        // Read once, so that the check and the engine agree on what has begun.
        LocalDateTime now = LocalDateTime.now(clock);
        ActiveWeek active = reader.read(teacherId);
        List<Cancellation> cancellations = cancellations(input, active.lessons(), now);
        Rearrangement week = rearranger.rearrange(new WeekChange(active.problem(),
                active.lessons().stream().map(ActiveLesson::lesson).toList(),
                cancellations, active.makeupHours(), momentOf(weekStart, now)));
        return RearrangedWeeks.of(weekStart, week, active.lessons(), active.names());
    }

    /** Everything that can be checked without the database. */
    private void checkForm(CancellationsInput input) {
        Problems problems = new Problems();
        problems.validate(validator, input);
        // Missing parts are already reported as REQUIRED by Bean Validation.
        if (input.weekStart() != null && input.weekStart().getDayOfWeek() != DayOfWeek.MONDAY) {
            problems.add("weekStart", ProblemCode.INVALID);
        }
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < input.cancellations().size(); i++) {
            CancellationInput entry = input.cancellations().get(i);
            if (entry != null && entry.lessonId() != null && !seen.add(entry.lessonId())) {
                problems.add(field(i), ProblemCode.DUPLICATE);
            }
        }
        problems.throwIfAny();
    }

    /** The cancelled lessons in the engine's form, none of them begun. */
    private static List<Cancellation> cancellations(CancellationsInput input,
            List<ActiveLesson> active, LocalDateTime now) {
        Map<Long, PlacedLesson> activeById = active.stream()
                .collect(Collectors.toMap(ActiveLesson::id, ActiveLesson::lesson));
        Problems problems = new Problems();
        List<Cancellation> cancellations = new ArrayList<>();
        for (int i = 0; i < input.cancellations().size(); i++) {
            CancellationInput entry = input.cancellations().get(i);
            PlacedLesson lesson = Optional.ofNullable(activeById.get(entry.lessonId()))
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "active lesson " + entry.lessonId()));
            if (!startOf(input.weekStart(), lesson.time()).isAfter(now)) {
                problems.add(field(i), ProblemCode.ALREADY_BEGUN);
            }
            cancellations.add(new Cancellation(lesson, entry.makeUp()));
        }
        problems.throwIfAny();
        return cancellations;
    }

    private static LocalDateTime startOf(LocalDate weekStart, WeekWindow time) {
        return weekStart.plusDays(time.day().getValue() - DayOfWeek.MONDAY.getValue())
                .atTime(time.start());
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

    private static String field(int index) {
        return "cancellations[" + index + "]";
    }
}
