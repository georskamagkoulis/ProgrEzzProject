package gr.skam.tutor.web;

import java.time.LocalDate;
import java.util.List;

import gr.skam.tutor.dto.CancellationInput;
import gr.skam.tutor.dto.CancellationsInput;
import gr.skam.tutor.dto.LessonTime;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.SeenWeek;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.service.AssistantService;
import gr.skam.tutor.service.RearrangementService;
import gr.skam.tutor.service.ScheduleService;
import gr.skam.tutor.service.TimetableService;

/** What a teacher does with timetables; through the services, until stage 5 adds the API. */
class TimetableSteps {

    private static final LocalDate A_MONDAY_TO_COME = LocalDate.of(2099, 9, 7);

    private final ScheduleService schedules;
    private final TimetableService timetables;
    private final AssistantService assistant;
    private final RearrangementService rearrangements;

    TimetableSteps(ScheduleService schedules, TimetableService timetables,
            AssistantService assistant, RearrangementService rearrangements) {
        this.schedules = schedules;
        this.timetables = timetables;
        this.assistant = assistant;
        this.rearrangements = rearrangements;
    }

    TimetableChoices build(Long teacherId) {
        return schedules.generate(teacherId);
    }

    /** Builds a timetable and starts using it. */
    void use(Long teacherId) {
        timetables.activate(teacherId, build(teacherId).best().id());
    }

    void activate(Long teacherId, Long timetableId) {
        timetables.activate(teacherId, timetableId);
    }

    Timetable active(Long teacherId) {
        return timetables.active(teacherId).orElseThrow();
    }

    void lockFirstLesson(Long teacherId) {
        assistant.lock(teacherId, firstLesson(teacherId));
    }

    /** Proposes a week without the first lesson, which is to be made up. */
    RearrangedWeek cancelFirstLesson(Long teacherId) {
        return rearrangements.rearrange(teacherId, new CancellationsInput(A_MONDAY_TO_COME,
                List.of(new CancellationInput(firstLesson(teacherId), true))));
    }

    /** Cancels the first lesson in one week, exactly as the engine proposes. */
    void confirmCancellation(Long teacherId, LocalDate weekStart, boolean makeUp) {
        CancellationsInput input = new CancellationsInput(weekStart,
                List.of(new CancellationInput(firstLesson(teacherId), makeUp)));
        RearrangedWeek week = rearrangements.rearrange(teacherId, input);
        List<LessonTime> after = week.lessons().stream()
                .map(it -> new LessonTime(it.id(), it.day(), it.start(), it.end()))
                .toList();
        rearrangements.confirm(teacherId, input, new SeenWeek(week.before(), after));
    }

    private Long firstLesson(Long teacherId) {
        return active(teacherId).lessons().getFirst().id();
    }
}
