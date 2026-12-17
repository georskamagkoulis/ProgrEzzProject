package gr.skam.tutor.engine;

import java.util.List;

import com.google.ortools.sat.CpModel;

/**
 * Keeps the teacher's forbidden times: a student's seat is closed in every candidate lesson of
 * the subject that overlaps one.
 *
 * <p>Only seats are closed, never a whole lesson: a group may still meet at that time without
 * the student. Leaving a lesson out is always allowed, so this never makes the model
 * infeasible; a lock on a forbidden time is reported before, by {@link LockedLessons}.
 */
final class ForbiddenTimes {

    private ForbiddenTimes() {
        // Static helper only.
    }

    /**
     * Closes the seats. A forbidden time of a student or subject no longer in the problem
     * matches no seat, so it closes nothing.
     *
     * <p>The rules are added in the model's own order of candidates and seats, never in the
     * order of {@code forbidden}: the same forbidden times in another order, or twice, give the
     * same model and so the same timetable.
     */
    static void addTo(CpModel model, TimetableModel timetable, List<ForbiddenTime> forbidden) {
        for (TimetableModel.Option option : timetable.options()) {
            Candidate candidate = option.candidate();
            option.seats().forEach((learnerId, seat) -> {
                if (forbidden.stream().anyMatch(rule -> rule.learnerId() == learnerId
                        && rule.forbids(candidate.subjectId(), candidate.startSlot(),
                                candidate.endSlot()))) {
                    model.addEquality(seat, 0);
                }
            });
        }
    }
}
