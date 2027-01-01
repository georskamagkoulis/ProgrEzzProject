package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.Score;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.engine.UnplacedLesson;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.BuildStamp;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.SavedGap;
import gr.skam.tutor.entity.SavedLesson;
import gr.skam.tutor.entity.SavedScore;
import gr.skam.tutor.entity.SavedSeat;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.WeeklyInterval;

/**
 * Turns the engine's timetables into entities to save, and saved ones back into the engine's
 * form, for the engine to build an alternative that differs from them.
 */
final class SavedSchedules {

    private SavedSchedules() {
        // Static helper only.
    }

    /**
     * A timetable to save.
     *
     * @param alternativeOf the id of the best timetable of the build; {@code null} for a best
     *                      timetable
     */
    static SavedTimetable toSaved(Teacher teacher, BuildStamp stamp, Schedule schedule,
            Long alternativeOf) {
        Score score = schedule.score();
        SavedTimetable timetable = new SavedTimetable(teacher, stamp, schedule.provenBest(),
                new SavedScore(Math.toIntExact(score.placementCost()),
                        Math.toIntExact(score.groupingCost()),
                        Math.toIntExact(score.preferenceCost()),
                        Math.toIntExact(score.travelMinutes()),
                        Math.toIntExact(score.brokenWishes())),
                alternativeOf);
        schedule.lessons().forEach(lesson -> addLesson(timetable, lesson));
        schedule.unplaced().forEach(gap -> timetable.addGap(
                new SavedGap(gap.learnerId(), gap.subjectId(), gap.missing())));
        return timetable;
    }

    /**
     * The saved timetable as the engine returned it, minus the lessons and seats deletions
     * took out; the score stays as it was saved. The locks it set aside are not saved, so none
     * are listed.
     */
    static Schedule toEngine(SavedTimetable saved) {
        List<PlacedLesson> lessons = saved.getLessons().stream()
                .map(SavedSchedules::lesson)
                .toList();
        List<UnplacedLesson> gaps = saved.getGaps().stream()
                .map(gap -> new UnplacedLesson(gap.studentId(), gap.subjectId(),
                        gap.missingLessons()))
                .toList();
        return new Schedule(lessons, gaps, score(saved), saved.isProvenBest(), List.of());
    }

    /** The score the engine gave the timetable when it was saved. */
    static Score score(SavedTimetable saved) {
        SavedScore score = saved.getScore();
        return new Score(score.placementCost(), score.groupingCost(), score.preferenceCost(),
                score.travelMinutes(), score.brokenWishes());
    }

    private static void addLesson(SavedTimetable timetable, PlacedLesson lesson) {
        WeekWindow time = lesson.time();
        List<SavedSeat> seats = lesson.seats().stream()
                .map(seat -> new SavedSeat(seat.learnerId(), seat.preferenceRank()))
                .toList();
        timetable.addLesson(lesson.subjectId(),
                new WeeklyInterval(time.day(), time.start(), time.end()),
                new LessonHome(lesson.hostLearnerId(), lesson.regionId()), seats);
    }

    /** A saved lesson as the engine returned it, minus the students erased since. */
    static PlacedLesson lesson(SavedLesson saved) {
        WeeklyInterval interval = saved.getInterval();
        LessonHome home = saved.getHome();
        List<Seat> seats = saved.getSeats().stream()
                .map(seat -> new Seat(seat.studentId(), seat.preferenceRank()))
                .toList();
        return new PlacedLesson(saved.getSubjectId(),
                new WeekWindow(interval.day(), interval.start(), interval.end()),
                home.hostStudentId(), home.regionId(), seats);
    }
}
