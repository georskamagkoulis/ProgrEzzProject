package gr.skam.tutor.dto;

import java.util.List;
import java.util.Objects;

/**
 * One reason why a saved timetable no longer matches today's data, with what it concerns.
 *
 * @param reason what changed
 * @param lessonIds the timetable's lessons it concerns, in week order; empty for
 *                  {@link ChangeReason#MAKEUP_HOURS_CHANGED} and
 *                  {@link ChangeReason#WISHES_CHANGED}, and for students who are in no
 *                  lesson of the timetable
 * @param studentIds the students it concerns, in ascending order; empty for the reasons
 *                   about lessons, whose students are in the lessons
 */
public record TimetableChange(ChangeReason reason, List<Long> lessonIds, List<Long> studentIds) {

    /** Checks the reason and copies the lists. */
    public TimetableChange {
        Objects.requireNonNull(reason, "reason");
        lessonIds = List.copyOf(lessonIds);
        studentIds = List.copyOf(studentIds);
    }
}
