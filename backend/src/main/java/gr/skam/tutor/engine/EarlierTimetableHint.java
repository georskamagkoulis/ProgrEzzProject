package gr.skam.tutor.engine;

import java.util.Optional;

import com.google.ortools.sat.CpModel;

/**
 * Suggests a timetable found before as the starting point of a solve: its lessons where the
 * model has the same lesson, everything else off. From there an alternative only has to move
 * a few lessons instead of building the week again.
 *
 * <p>Lessons the model no longer has (the data changed) are left out; a hint never has to be a
 * valid timetable, the solver repairs it.
 */
final class EarlierTimetableHint {

    private EarlierTimetableHint() {
        // Static helper only.
    }

    /** Replaces the model's hints with the lessons of {@code earlier}. */
    static void addTo(CpModel model, TimetableModel timetable, Schedule earlier) {
        model.clearHints();
        for (TimetableModel.Option option : timetable.options()) {
            Optional<PlacedLesson> same = earlier.lessons().stream()
                    .filter(lesson -> isTheSameLesson(option, lesson))
                    .findFirst();
            model.addHint(option.happens(), same.isPresent());
            option.seats().forEach((id, seat) -> model.addHint(seat, same
                    .map(lesson -> lesson.seats().stream()
                            .anyMatch(taken -> taken.learnerId() == id))
                    .orElse(false)));
        }
    }

    private static boolean isTheSameLesson(TimetableModel.Option option, PlacedLesson lesson) {
        Candidate candidate = option.candidate();
        return candidate.subjectId() == lesson.subjectId()
                && candidate.startSlot() == lesson.time().startSlot()
                && candidate.endSlot() == lesson.time().endSlot()
                && candidate.regionId() == lesson.regionId()
                && lesson.seats().stream()
                        .allMatch(seat -> option.seats().containsKey(seat.learnerId()));
    }
}
