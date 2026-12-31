package gr.skam.tutor.service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import gr.skam.tutor.dto.LessonChange;
import gr.skam.tutor.dto.TeachingWeek;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

/** Reads through the services that the screens use, so a file never shows more than they do. */
@Service
class DefaultTimetableExcel implements TimetableExcel {

    private final TimetableService timetables;
    private final TeachingWeekService weeks;

    DefaultTimetableExcel(TimetableService timetables, TeachingWeekService weeks) {
        this.timetables = timetables;
        this.weeks = weeks;
    }

    @Override
    public byte[] everyWeek(Long teacherId) {
        Timetable timetable = timetables.active(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("active of " + teacherId));
        return LessonSheet.everyWeek(timetable.lessons());
    }

    @Override
    public byte[] week(Long teacherId, LocalDate weekStart) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(weekStart, "weekStart");
        TeachingWeek week = weeks.week(teacherId, weekStart);
        List<TimetableLesson> lessons = Stream
                .concat(week.lessons().stream(), week.notHeld().stream())
                .sorted(TimetableLesson.WEEK_ORDER)
                .toList();
        return LessonSheet.week(weekStart, lessons, notes(week));
    }

    /** What is unusual about a lesson this week, by its id. */
    private static Map<Long, String> notes(TeachingWeek week) {
        Map<Long, String> notes = new HashMap<>();
        week.moves().forEach(move -> notes.put(move.lesson().id(), "Άλλαξε ώρα" + usual(move)));
        week.makeUps().forEach(makeUp ->
                notes.put(makeUp.lesson().id(), "Αναπλήρωση" + usual(makeUp)));
        week.notHeld().forEach(lesson -> notes.put(lesson.id(), "Δεν γίνεται"));
        return notes;
    }

    /** For example {@code  (κανονικά Τρίτη 16:00-17:00)}, with a space in front. */
    private static String usual(LessonChange change) {
        TimetableLesson usual = change.lesson();
        return " (κανονικά " + MailText.day(usual.day()) + " " + usual.start() + "-" + usual.end()
                + ")";
    }
}
