package gr.skam.tutor.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;

/**
 * One student's lessons in one week.
 *
 * @param weekStart the Monday of the week
 * @param lessons every lesson they are in, changed or not
 */
record StudentWeek(LocalDate weekStart, List<WeekLesson> lessons) {

    StudentWeek {
        lessons = List.copyOf(lessons);
    }

    static StudentWeek of(Long studentId, LocalDate weekStart, List<WeekLesson> week) {
        return new StudentWeek(weekStart, week.stream()
                .filter(lesson -> lesson.usual().seats().stream()
                        .anyMatch(seat -> studentId.equals(seat.learnerId())))
                .toList());
    }

    /** The lessons that are not at their usual time, or do not take place. */
    List<WeekLesson> changes() {
        return lessons.stream().filter(WeekLesson::isChanged).toList();
    }

    /** When the last changed lesson begins, at its usual or its new time; empty without changes. */
    Optional<LocalDateTime> lastChange() {
        return changes().stream()
                .flatMap(lesson -> Stream.concat(Stream.of(lesson.usual()),
                        lesson.thisWeek().stream()))
                .map(lesson -> WeekDates.startOf(weekStart, lesson.time()))
                .max(Comparator.naturalOrder());
    }

    /** The same text for the same changes only, to keep and compare; empty without changes. */
    String summary() {
        return changes().stream()
                .map(lesson -> "s" + lesson.usual().subjectId() + " r" + lesson.usual().regionId()
                        + " " + text(lesson.usual().time()) + ">" + lesson.thisWeek()
                                .map(PlacedLesson::time).map(StudentWeek::text).orElse("-"))
                .sorted()
                .collect(Collectors.joining(";"));
    }

    private static String text(WeekWindow time) {
        return time.day().getValue() + " " + time.start() + "-" + time.end();
    }
}
