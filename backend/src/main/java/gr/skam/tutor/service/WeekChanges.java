package gr.skam.tutor.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.WeekLessonChange;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;

/** Works out what to save for a confirmed week: how it differs from the timetable. */
final class WeekChanges {

    private WeekChanges() {
        // Static helper only.
    }

    /**
     * Every change of the week, against the timetable and not against the week as it stood:
     * what an earlier confirmation changed is in here again, where it still holds.
     *
     * @param before the week as it stood, with the cancellations confirmed earlier
     * @param input the new cancellations
     * @param after the confirmed proposal
     * @return one change for each lesson that was cancelled or is not at its usual time
     */
    static List<WeekLessonChange> of(List<WeekLesson> before, CancellationsInput input,
            RearrangedWeek after) {
        Map<Long, TimetableLesson> afterById = after.lessons().stream()
                .collect(Collectors.toMap(TimetableLesson::id, Function.identity()));
        Set<Long> cancelledNow = input.cancellations().stream()
                .map(CancellationInput::lessonId)
                .collect(Collectors.toSet());
        return before.stream()
                .flatMap(lesson -> {
                    Optional<WeeklyInterval> time = Optional
                            .ofNullable(afterById.get(lesson.id()))
                            .map(it -> new WeeklyInterval(it.day(), it.start(), it.end()));
                    int cancellations = lesson.cancellations()
                            + (cancelledNow.contains(lesson.id()) ? 1 : 0);
                    return cancellations == 0 && time.equals(Optional.of(usualTime(lesson)))
                            ? Stream.empty()
                            : Stream.of(new WeekLessonChange(lesson.id(), after.weekStart(),
                                    cancellations, time.orElse(null)));
                })
                .toList();
    }

    private static WeeklyInterval usualTime(WeekLesson lesson) {
        WeekWindow usual = lesson.usual().time();
        return new WeeklyInterval(usual.day(), usual.start(), usual.end());
    }
}
