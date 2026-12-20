package gr.skam.tutor.service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import gr.skam.tutor.dto.LessonChange;
import gr.skam.tutor.dto.LessonTime;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.engine.LessonMove;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Rearrangement;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.service.ActiveWeekReader.ActiveLesson;

/** Puts names, and the ids of the active timetable's lessons, on the engine's week. */
final class RearrangedWeeks {

    private RearrangedWeeks() {
        // Static helper only.
    }

    /**
     * Identifies a lesson within one week: a student hosts at most one lesson at a time. The
     * whole lesson would not do, because the ranks of its seats change with its time.
     */
    private record Place(long hostId, WeekWindow time) {

        static Place of(PlacedLesson lesson) {
            return new Place(lesson.hostLearnerId(), lesson.time());
        }
    }

    /**
     * The week to show.
     *
     * @param weekStart the Monday of the week
     * @param week the engine's answer
     * @param active the lessons the engine rearranged
     * @param names today's names
     * @return the week; a moved lesson keeps its id
     */
    static RearrangedWeek of(LocalDate weekStart, Rearrangement week,
            List<ActiveLesson> active, NameBook names) {
        Map<Place, Long> usualIds = new HashMap<>();
        active.forEach(lesson -> usualIds.put(Place.of(lesson.lesson()), lesson.id()));
        // Moved lessons last: one may take the usual time of another lesson at the same home.
        Map<Place, Long> idsThisWeek = new HashMap<>(usualIds);
        Stream.concat(week.makeUps().stream(), week.moves().stream())
                .forEach(move -> idsThisWeek.put(
                        new Place(move.lesson().hostLearnerId(), move.to()),
                        usualIds.get(Place.of(move.lesson()))));
        return new RearrangedWeek(weekStart, timesOf(active),
                lessons(week.lessons(), idsThisWeek, names),
                changes(week.makeUps(), usualIds, names),
                changes(week.moves(), usualIds, names),
                lessons(week.noMakeUp(), usualIds, names),
                week.provenBest());
    }

    /** When each lesson takes place. */
    static List<LessonTime> timesOf(List<ActiveLesson> lessons) {
        return lessons.stream()
                .map(lesson -> {
                    WeekWindow time = lesson.lesson().time();
                    return new LessonTime(lesson.id(), time.day(), time.start(), time.end());
                })
                .toList();
    }

    private static List<LessonChange> changes(List<LessonMove> moves, Map<Place, Long> ids,
            NameBook names) {
        return moves.stream()
                .map(move -> new LessonChange(lesson(move.lesson(), ids, names),
                        move.to().day(), move.to().start(), move.to().end()))
                .toList();
    }

    private static List<TimetableLesson> lessons(List<PlacedLesson> lessons,
            Map<Place, Long> ids, NameBook names) {
        return lessons.stream()
                .map(lesson -> lesson(lesson, ids, names))
                .toList();
    }

    private static TimetableLesson lesson(PlacedLesson lesson, Map<Place, Long> ids,
            NameBook names) {
        return lesson(ids.get(Place.of(lesson)), lesson, names);
    }

    /** One lesson to show: its id in the active timetable, and today's names. */
    static TimetableLesson lesson(Long id, PlacedLesson lesson, NameBook names) {
        WeekWindow time = lesson.time();
        List<TimetableSeat> seats = lesson.seats().stream()
                .map(seat -> new TimetableSeat(seat.learnerId(),
                        names.student(seat.learnerId()), seat.preferenceRank()))
                .toList();
        return new TimetableLesson(id, time.day(), time.start(),
                time.end(), names.subject(lesson.subjectId()),
                names.student(lesson.hostLearnerId()), names.region(lesson.regionId()), seats);
    }
}
