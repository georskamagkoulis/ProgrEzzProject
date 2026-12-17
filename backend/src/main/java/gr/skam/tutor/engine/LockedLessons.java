package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.ortools.sat.CpModel;

/**
 * The lessons the teacher locked: checked before the solver starts, then fixed in the model.
 *
 * <p>Each locked lesson must be one of the model's candidate lessons with the same subject,
 * time, host region and students, and its host must still live in that region; it then takes
 * place with exactly those students. No student of it may have its subject forbidden at its
 * time. The locked lessons together must obey the rules every timetable obeys: no overlap,
 * time for the trip between two lessons of a day in a row (or a lesson and the tutoring
 * school), one lesson of a subject a day for a student, and no more lessons than a student
 * asked for. When they do, a timetable that keeps them all exists (the others may be left
 * out), so the solver never meets a locked lesson it cannot keep.
 */
final class LockedLessons {

    private static final Comparator<PlacedLesson> WEEK_ORDER = Comparator
            .comparingInt((PlacedLesson lesson) -> lesson.time().startSlot());

    /** A locked lesson and the candidate that is the same lesson. */
    private record Kept(PlacedLesson lesson, TimetableModel.Option option) {
    }

    /** A stop of a day, a kept lesson or empty for the tutoring school. */
    private record Stop(WeekWindow time, long regionId, Optional<PlacedLesson> lesson) {
    }

    /** A student's lessons of a subject. */
    private record StudentSubject(long learnerId, long subjectId) {
    }

    private final ScheduleProblem problem;
    private final List<LockConflict> conflicts = new ArrayList<>();

    private LockedLessons(ScheduleProblem problem) {
        this.problem = problem;
    }

    /**
     * Fixes the problem's locked lessons in the model.
     *
     * @throws LockedLessonsException if the locked lessons cannot all be kept, with at least
     *         one conflict for each lock that breaks a rule (a trip is checked only between
     *         lessons that do not overlap); the model is then left unchanged
     */
    static void addTo(CpModel model, TimetableModel timetable, ScheduleProblem problem) {
        LockedLessons locks = new LockedLessons(problem);
        List<Kept> kept = locks.match(timetable);
        locks.checkPairs(kept);
        locks.checkDays(kept);
        locks.checkLessonsPerWeek(kept, timetable);
        locks.checkForbidden(kept);
        if (!locks.conflicts.isEmpty()) {
            List<LockConflict> found = locks.conflicts.stream()
                    .sorted(Comparator.comparing(LockConflict::lesson, WEEK_ORDER))
                    .toList();
            throw new LockedLessonsException(found);
        }
        for (Kept lock : kept) {
            model.addEquality(lock.option().happens(), 1);
            lock.lesson().seats().forEach(seat -> model.addEquality(
                    lock.option().seats().get(seat.learnerId()), 1));
        }
    }

    private List<Kept> match(TimetableModel timetable) {
        List<Kept> kept = new ArrayList<>();
        problem.adjustments().locked().stream().sorted(WEEK_ORDER).forEach(lesson -> timetable
                .options()
                .stream()
                .filter(option -> SameLesson.is(option, lesson))
                .findFirst()
                .filter(option -> hostStillLivesThere(lesson, timetable))
                .ifPresentOrElse(option -> kept.add(new Kept(lesson, option)),
                        () -> conflict(LockConflict.Kind.NO_LONGER_FITS, lesson,
                                Optional.empty())));
        return kept;
    }

    /**
     * Whether the host is a student of the lesson who still lives in its region. A group
     * candidate seats students of any region, but the model wants one of the host region: the
     * host's seat, fixed with the lock, is then that one.
     */
    private static boolean hostStillLivesThere(PlacedLesson lesson, TimetableModel timetable) {
        return lesson.seats().stream()
                .anyMatch(seat -> seat.learnerId() == lesson.hostLearnerId())
                && timetable.learner(lesson.hostLearnerId()).regionId() == lesson.regionId();
    }

    /** Overlaps, and the same subject twice a day for a student, between any two locks. */
    private void checkPairs(List<Kept> kept) {
        for (int later = 1; later < kept.size(); later++) {
            PlacedLesson next = kept.get(later).lesson();
            for (int earlier = 0; earlier < later; earlier++) {
                PlacedLesson first = kept.get(earlier).lesson();
                if (School.overlap(first.time(), next.time())) {
                    conflict(LockConflict.Kind.OVERLAP, next, Optional.of(first));
                } else if (first.subjectId() == next.subjectId()
                        && first.time().day() == next.time().day() && shareAStudent(first,
                                next)) {
                    conflict(LockConflict.Kind.SAME_SUBJECT_SAME_DAY, next, Optional.of(first));
                }
            }
        }
    }

    /** The trips between stops of a day in a row; overlapping stops are reported already. */
    private void checkDays(List<Kept> kept) {
        List<Stop> stops = new ArrayList<>();
        kept.forEach(lock -> stops.add(new Stop(lock.lesson().time(), lock.lesson().regionId(),
                Optional.of(lock.lesson()))));
        problem.school().ifPresent(school -> school.hours().forEach(hour -> stops.add(
                new Stop(hour, school.regionId(), Optional.empty()))));
        stops.sort(Comparator.comparingInt(stop -> stop.time().startSlot()));
        for (int index = 1; index < stops.size(); index++) {
            Stop first = stops.get(index - 1);
            Stop next = stops.get(index);
            int gapMinutes = (next.time().startSlot() - first.time().endSlot())
                    * WeekWindow.SLOT_MINUTES;
            boolean sameDay = first.time().day() == next.time().day();
            if (sameDay && gapMinutes >= 0
                    && gapMinutes < problem.travel().minutes(first.regionId(), next.regionId())) {
                tooFar(first, next);
            }
        }
    }

    private void tooFar(Stop first, Stop next) {
        if (first.lesson().isEmpty() || next.lesson().isEmpty()) {
            PlacedLesson lesson = first.lesson().or(next::lesson).orElseThrow();
            conflict(LockConflict.Kind.NO_TIME_TO_TRAVEL_TO_SCHOOL, lesson, Optional.empty());
        } else {
            conflict(LockConflict.Kind.NO_TIME_TO_TRAVEL, next.lesson().orElseThrow(),
                    first.lesson());
        }
    }

    private void checkLessonsPerWeek(List<Kept> kept, TimetableModel timetable) {
        Map<StudentSubject, Integer> lessonsSoFar = new HashMap<>();
        for (Kept lock : kept) {
            PlacedLesson lesson = lock.lesson();
            boolean tooMany = false;
            for (Seat seat : lesson.seats()) {
                int count = lessonsSoFar.merge(new StudentSubject(seat.learnerId(),
                        lesson.subjectId()), 1, Integer::sum);
                // The lesson matched a candidate, so the student takes the subject.
                tooMany |= count > timetable.learner(seat.learnerId())
                        .course(lesson.subjectId())
                        .map(Course::lessonsPerWeek)
                        .orElse(0);
            }
            if (tooMany) {
                conflict(LockConflict.Kind.MORE_THAN_LESSONS_PER_WEEK, lesson,
                        Optional.empty());
            }
        }
    }

    /** A lock on a time the teacher also forbade to one of its students. */
    private void checkForbidden(List<Kept> kept) {
        for (Kept lock : kept) {
            PlacedLesson lesson = lock.lesson();
            if (problem.adjustments().forbidden().stream()
                    .anyMatch(rule -> rule.forbids(lesson))) {
                conflict(LockConflict.Kind.FORBIDDEN, lesson, Optional.empty());
            }
        }
    }

    private static boolean shareAStudent(PlacedLesson one, PlacedLesson other) {
        return one.seats().stream().anyMatch(seat -> other.seats().stream()
                .anyMatch(otherSeat -> otherSeat.learnerId() == seat.learnerId()));
    }

    private void conflict(LockConflict.Kind kind, PlacedLesson lesson,
            Optional<PlacedLesson> other) {
        conflicts.add(new LockConflict(kind, lesson, other));
    }
}
