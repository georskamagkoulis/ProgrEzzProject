package gr.skam.tutor.devdata;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableGap;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;

/**
 * Writes a timetable as plain lines, for reading it in the dev log. Not a user interface: the
 * app shows timetables in stage 5.
 */
final class TimetableText {

    private TimetableText() {
    }

    /**
     * Returns one line for the summary, one per lesson in week order, and one per student's
     * subject that did not fit.
     *
     * @param timetable the timetable to write; must not be {@code null}
     * @return the lines, without line breaks; unmodifiable
     */
    static List<String> lines(Timetable timetable) {
        return Stream.of(Stream.of(summary(timetable)),
                        timetable.lessons().stream().map(TimetableText::lesson),
                        timetable.gaps().stream().map(TimetableText::gap))
                .flatMap(Function.identity())
                .toList();
    }

    private static String summary(Timetable timetable) {
        String quality = (timetable.provenBest() ? "proven best" : "best found in time")
                + (timetable.needsRebuild() ? ", NEEDS REBUILD" : "");
        return "Timetable (" + quality + "): lessons " + timetable.lessons().size()
                + ", subjects not fully placed " + timetable.gaps().size();
    }

    /** For example {@code TUESDAY 17:00-18:30 Αρχαία, Γαλάτσι at Άννα: Άννα #1, Νίκος #2}. */
    private static String lesson(TimetableLesson lesson) {
        String students = lesson.students().stream()
                .map(TimetableText::seat)
                .collect(Collectors.joining(", "));
        return lesson.day() + " " + lesson.start() + "-" + lesson.end() + " " + lesson.subject()
                + ", " + lesson.region() + " at " + lesson.host() + ": " + students;
    }

    /** The student and the rank of the preference the lesson falls in. */
    private static String seat(TimetableSeat seat) {
        return seat.fullName() + " #" + seat.preferenceRank();
    }

    private static String gap(TimetableGap gap) {
        return "Not placed: " + gap.fullName() + ", " + gap.subject() + ", "
                + gap.missingLessons() + " lesson(s) missing";
    }
}
