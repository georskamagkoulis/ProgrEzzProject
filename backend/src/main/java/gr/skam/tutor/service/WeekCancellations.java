package gr.skam.tutor.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.engine.Cancellation;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;

/** Checks the cancellations of a week and turns them into the engine's form. */
final class WeekCancellations {

    /** How many lessons a teacher can cancel in one week, over all its confirmed changes. */
    private static final int MAX_PER_WEEK = 2;

    private static final String FIELD = "cancellations";

    private WeekCancellations() {
        // Static helper only.
    }

    /** Records DUPLICATE for each lesson cancelled twice in one submission. */
    static void checkRepeats(Problems problems, CancellationsInput input) {
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < input.cancellations().size(); i++) {
            CancellationInput entry = input.cancellations().get(i);
            if (entry != null && entry.lessonId() != null && !seen.add(entry.lessonId())) {
                problems.add(entryField(i), ProblemCode.DUPLICATE);
            }
        }
    }

    /** How many more lessons can be cancelled in the week. */
    static int leftIn(List<WeekLesson> week) {
        return MAX_PER_WEEK - week.stream().mapToInt(WeekLesson::cancellations).sum();
    }

    /**
     * The cancelled lessons, each at its time this week.
     *
     * @param input the cancellations, already checked as a form
     * @param week the week as it stands
     * @param now the moment they are made
     * @throws ResourceNotFoundException if a lesson is not in the week
     * @throws InvalidScheduleDataException if a lesson does not take place any more or has
     *         begun, or the week would have too many cancellations
     */
    static List<Cancellation> toEngine(CancellationsInput input, List<WeekLesson> week,
            LocalDateTime now) {
        Map<Long, WeekLesson> weekById = week.stream()
                .collect(Collectors.toMap(WeekLesson::id, Function.identity()));
        Problems problems = new Problems();
        if (input.cancellations().size() > leftIn(week)) {
            problems.add(FIELD, ProblemCode.TOO_LONG);
        }
        List<Cancellation> cancellations = new ArrayList<>();
        for (int i = 0; i < input.cancellations().size(); i++) {
            int index = i;
            CancellationInput entry = input.cancellations().get(i);
            WeekLesson lesson = Optional.ofNullable(weekById.get(entry.lessonId()))
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "active lesson " + entry.lessonId()));
            Optional<ProblemCode> refusal = refusal(lesson, input.weekStart(), now);
            refusal.ifPresent(code -> problems.add(entryField(index), code));
            // The usual day too: a lesson already made up is not sent back to the day it was
            // first cancelled on.
            lesson.thisWeek().ifPresent(thisWeek -> cancellations.add(new Cancellation(
                    thisWeek, entry.makeUp(), Set.of(lesson.usual().time().day()))));
        }
        problems.throwIfAny();
        return cancellations;
    }

    private static Optional<ProblemCode> refusal(WeekLesson lesson, LocalDate weekStart,
            LocalDateTime now) {
        Optional<PlacedLesson> thisWeek = lesson.thisWeek();
        if (thisWeek.isEmpty()) {
            return Optional.of(ProblemCode.ALREADY_CANCELLED);
        }
        return WeekDates.startOf(weekStart, thisWeek.get().time()).isAfter(now)
                ? Optional.empty()
                : Optional.of(ProblemCode.ALREADY_BEGUN);
    }

    private static String entryField(int index) {
        return FIELD + "[" + index + "]";
    }
}
