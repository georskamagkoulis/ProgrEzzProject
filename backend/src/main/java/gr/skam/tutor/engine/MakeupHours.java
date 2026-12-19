package gr.skam.tutor.engine;

import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The spare hours of a week, only for lessons made up after a cancellation: when the teacher
 * keeps time for them, and when each student said they could come.
 *
 * <p>Part of a {@link WeekChange} and never of a {@link ScheduleProblem}, so a build cannot
 * place a lesson in them.
 *
 * @param offered the teacher's spare hours
 * @param byLearner the windows each student can make, by student id; a student who is not
 *                  listed can make none. They open no hours by themselves: a lesson also lies
 *                  inside the teacher's hours, which may have changed since the student
 *                  answered
 */
public record MakeupHours(List<WeekWindow> offered, Map<Long, List<WeekWindow>> byLearner) {

    /** No spare hours: a lesson is made up only inside the offered hours. */
    public static final MakeupHours NONE = new MakeupHours(List.of(), Map.of());

    /**
     * Keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a part, or an element of one, is {@code null}
     */
    public MakeupHours {
        offered = List.copyOf(offered);
        byLearner = Map.copyOf(byLearner.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                        entry -> List.copyOf(entry.getValue()))));
    }

    /**
     * Tells whether the student's windows hold the whole of {@code [startSlot, endSlot)}.
     * Unlike preferences ({@link Learner#rankOf}), touching windows combine: they have no rank,
     * so a lesson across two of them is simply a time the student can make.
     */
    boolean suits(long learnerId, int startSlot, int endSlot) {
        BitSet free = new BitSet();
        byLearner.getOrDefault(learnerId, List.of())
                .forEach(window -> free.set(window.startSlot(), window.endSlot()));
        return free.nextClearBit(startSlot) >= endSlot;
    }
}
