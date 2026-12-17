package gr.skam.tutor.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.google.ortools.sat.CpModel;

/**
 * The lessons the teacher locked: checked before the solver starts, kept or set aside, and the
 * kept ones fixed in the model.
 *
 * <p>A locked lesson must be one of the model's candidate lessons with the same subject, time,
 * host region and students, and its host must still live in that region; it then takes place
 * with exactly those students. No student of it may have its subject forbidden at its time.
 * The kept locks together must obey the rules every timetable obeys: no overlap, time for the
 * trip between two stops of a day in a row (lessons or the tutoring school), one lesson of a
 * subject a day for a student, and no more lessons than a student asked for. When they do, a
 * timetable that keeps them all exists (the others may be left out), so the solver never meets
 * a locked lesson it cannot keep.
 *
 * <p>The newest lock wins: the locks are tried newest first, each kept if it obeys the rules
 * together with the locks kept before it, and set aside otherwise with the first rule it
 * breaks. So a lock is set aside only for the data or for newer locks, never for older ones,
 * and the same locks always give the same choice.
 */
final class LockedLessons {

    private static final Comparator<LessonLock> WEEK_ORDER = Comparator
            .comparingInt((LessonLock lock) -> lock.lesson().time().startSlot())
            .thenComparingLong(LessonLock::id);

    /**
     * What became of the problem's locks.
     *
     * @param kept the lessons of the kept locks, whose hosts the timetable keeps
     * @param setAside the locks set aside, in week order
     */
    record Outcome(List<PlacedLesson> kept, List<LockConflict> setAside) {

        Outcome {
            kept = List.copyOf(kept);
            setAside = List.copyOf(setAside);
        }
    }

    /** A kept lock and the candidate that is the same lesson. */
    private record Kept(LessonLock lock, TimetableModel.Option option) {

        PlacedLesson lesson() {
            return lock.lesson();
        }
    }

    /** A stop of a day: a kept or tried lock, or empty for the tutoring school. */
    private record Stop(WeekWindow time, long regionId, Optional<LessonLock> lock) {
    }

    private final ScheduleProblem problem;
    private final TimetableModel timetable;
    private final List<Kept> kept = new ArrayList<>();

    private LockedLessons(ScheduleProblem problem, TimetableModel timetable) {
        this.problem = problem;
        this.timetable = timetable;
    }

    /**
     * Keeps the problem's locked lessons that can be kept, newest first, and fixes them in the
     * model; the others are set aside and leave the model unchanged.
     *
     * @return the kept lessons and the locks set aside, each with the first rule it breaks
     */
    static Outcome addTo(CpModel model, TimetableModel timetable, ScheduleProblem problem) {
        LockedLessons locks = new LockedLessons(problem, timetable);
        List<LockConflict> setAside = new ArrayList<>();
        for (LessonLock lock : problem.adjustments().locked().reversed()) {
            locks.tryToKeep(lock).ifPresent(setAside::add);
        }
        for (Kept lock : locks.kept) {
            model.addEquality(lock.option().happens(), 1);
            lock.lesson().seats().forEach(seat -> model.addEquality(
                    lock.option().seats().get(seat.learnerId()), 1));
        }
        setAside.sort(Comparator.comparing(LockConflict::lock, WEEK_ORDER));
        return new Outcome(locks.kept.stream().map(Kept::lesson).toList(), setAside);
    }

    /** Keeps the lock if it can be kept with the locks kept so far. */
    private Optional<LockConflict> tryToKeep(LessonLock lock) {
        Optional<TimetableModel.Option> option = timetable.options().stream()
                .filter(candidate -> SameLesson.is(candidate, lock.lesson()))
                .findFirst()
                .filter(candidate -> hostStillLivesThere(lock.lesson()));
        if (option.isEmpty()) {
            return conflict(LockConflict.Kind.NO_LONGER_FITS, lock, Optional.empty());
        }
        // In this order: trips() takes for granted that no kept lock overlaps this one.
        Optional<LockConflict> conflict = forbidden(lock)
                .or(() -> withKeptLessons(lock))
                .or(() -> lessonsPerWeek(lock))
                .or(() -> trips(lock));
        if (conflict.isEmpty()) {
            kept.add(new Kept(lock, option.get()));
        }
        return conflict;
    }

    /**
     * Whether the host is a student of the lesson who still lives in its region. A group
     * candidate seats students of any region, but the model wants one of the host region: the
     * host's seat, fixed with the lock, is then that one.
     */
    private boolean hostStillLivesThere(PlacedLesson lesson) {
        return lesson.seats().stream()
                .anyMatch(seat -> seat.learnerId() == lesson.hostLearnerId())
                && timetable.learner(lesson.hostLearnerId()).regionId() == lesson.regionId();
    }

    /** A lock on a time the teacher also forbade to one of its students. */
    private Optional<LockConflict> forbidden(LessonLock lock) {
        if (problem.adjustments().forbidden().stream()
                .anyMatch(rule -> rule.forbids(lock.lesson()))) {
            return conflict(LockConflict.Kind.FORBIDDEN, lock, Optional.empty());
        }
        return Optional.empty();
    }

    /** An overlap, or the same subject twice a day for a student, with a kept lock. */
    private Optional<LockConflict> withKeptLessons(LessonLock lock) {
        PlacedLesson lesson = lock.lesson();
        for (Kept other : kept) {
            PlacedLesson keptLesson = other.lesson();
            if (School.overlap(keptLesson.time(), lesson.time())) {
                return conflict(LockConflict.Kind.OVERLAP, lock, Optional.of(other.lock()));
            }
            if (keptLesson.subjectId() == lesson.subjectId()
                    && keptLesson.time().day() == lesson.time().day()
                    && shareAStudent(keptLesson, lesson)) {
                return conflict(LockConflict.Kind.SAME_SUBJECT_SAME_DAY, lock,
                        Optional.of(other.lock()));
            }
        }
        return Optional.empty();
    }

    /** More kept lessons of the subject, with this one, than a student of it takes a week. */
    private Optional<LockConflict> lessonsPerWeek(LessonLock lock) {
        PlacedLesson lesson = lock.lesson();
        boolean tooMany = lesson.seats().stream().anyMatch(seat -> {
            long keptOfSubject = kept.stream()
                    .map(Kept::lesson)
                    .filter(other -> other.subjectId() == lesson.subjectId())
                    .filter(other -> other.seats().stream()
                            .anyMatch(otherSeat -> otherSeat.learnerId() == seat.learnerId()))
                    .count();
            // The lesson matched a candidate, so the student takes the subject.
            return keptOfSubject + 1 > timetable.learner(seat.learnerId())
                    .course(lesson.subjectId())
                    .map(Course::lessonsPerWeek)
                    .orElse(0);
        });
        if (tooMany) {
            return conflict(LockConflict.Kind.MORE_THAN_LESSONS_PER_WEEK, lock,
                    Optional.empty());
        }
        return Optional.empty();
    }

    /**
     * The trips from the stop before the lock and to the stop after it, on its day. Neither
     * overlaps it: kept locks were checked, and lessons lie in offered hours, which never
     * overlap the school's. The trip between the two neighbours goes away, which no rule needs.
     */
    private Optional<LockConflict> trips(LessonLock lock) {
        Stop tried = new Stop(lock.lesson().time(), lock.lesson().regionId(), Optional.of(lock));
        List<Stop> stops = new ArrayList<>(List.of(tried));
        kept.forEach(other -> stops.add(new Stop(other.lesson().time(),
                other.lesson().regionId(), Optional.of(other.lock()))));
        problem.school().ifPresent(school -> school.hours().forEach(hour -> stops.add(
                new Stop(hour, school.regionId(), Optional.empty()))));
        stops.sort(Comparator.comparingInt(stop -> stop.time().startSlot()));
        int index = stops.indexOf(tried);
        Optional<LockConflict> before = Optional.empty();
        if (index > 0) {
            before = tripTooShort(stops.get(index - 1), tried, lock);
        }
        if (before.isPresent() || index == stops.size() - 1) {
            return before;
        }
        return tripTooShort(tried, stops.get(index + 1), lock);
    }

    /**
     * A conflict if the trip from {@code first} to {@code next}, one of them the tried lock,
     * is too short; the conflict names the other one, the neighbour.
     */
    private Optional<LockConflict> tripTooShort(Stop first, Stop next, LessonLock lock) {
        int gapMinutes = (next.time().startSlot() - first.time().endSlot())
                * WeekWindow.SLOT_MINUTES;
        if (first.time().day() != next.time().day()
                || gapMinutes >= problem.travel().minutes(first.regionId(), next.regionId())) {
            return Optional.empty();
        }
        Stop neighbour = first.lock().filter(lock::equals).isPresent() ? next : first;
        return neighbour.lock()
                .map(keptLock -> conflict(LockConflict.Kind.NO_TIME_TO_TRAVEL, lock,
                        Optional.of(keptLock)))
                .orElseGet(() -> conflict(LockConflict.Kind.NO_TIME_TO_TRAVEL_TO_SCHOOL, lock,
                        Optional.empty()));
    }

    private static boolean shareAStudent(PlacedLesson one, PlacedLesson other) {
        return one.seats().stream().anyMatch(seat -> other.seats().stream()
                .anyMatch(otherSeat -> otherSeat.learnerId() == seat.learnerId()));
    }

    private static Optional<LockConflict> conflict(LockConflict.Kind kind, LessonLock lock,
            Optional<LessonLock> other) {
        return Optional.of(new LockConflict(kind, lock, other));
    }
}
