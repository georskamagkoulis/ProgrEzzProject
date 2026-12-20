package gr.skam.tutor.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What the teacher saw when they pressed "confirm": the week a proposal started from and the
 * week it led to. Both come from the {@link RearrangedWeek}; their order does not matter.
 *
 * <p>The start counts too: the same cancellation may lead to the same times from a week that
 * was changed in between, and would then undo that change without a word.
 *
 * @param before when each lesson took place before the new cancellations
 * @param after when each lesson takes place after them
 */
public record SeenWeek(List<LessonTime> before, List<LessonTime> after) {

    /** Copies the lists; a missing list becomes empty, and matches no week with lessons. */
    public SeenWeek {
        before = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(before)));
        after = Collections.unmodifiableList(new ArrayList<>(Inputs.orEmpty(after)));
    }
}
