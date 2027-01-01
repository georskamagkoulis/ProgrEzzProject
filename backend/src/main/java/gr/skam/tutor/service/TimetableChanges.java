package gr.skam.tutor.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.ChangeReason;
import gr.skam.tutor.dto.TimetableChange;
import gr.skam.tutor.entity.OfferedHours;
import gr.skam.tutor.entity.SavedLesson;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.WeeklyInterval;

/**
 * Compares a saved timetable with today's data, and says how they differ (stage 5 decision
 * 2). The teacher's own data is compared as it is: a change that touches no lesson shows
 * nothing, and a change undone no longer shows. The students and the wishes are the exceptions: a
 * student registered after the build, or whose answer was saved different since, even with a
 * corrected name and even if a later answer is the same as the first, counts as changed, as the
 * student list shows it ({@code StudentSummary.changedSinceTimetable}); and so do wishes changed
 * since, because the timetable was not built to keep them.
 *
 * <p>Only an overlap counts as the school falling on a lesson: a school that starts as a
 * lesson ends, in another region, is not shown, nor are changed travel times.
 */
final class TimetableChanges {

    private TimetableChanges() {
        // Static helper only.
    }

    /**
     * Lists how today's data differs from the data the timetable was built with.
     *
     * @param timetable the saved timetable
     * @param today the teacher's data now
     * @return at most one change per reason, in the order of {@link ChangeReason}; empty if
     *         nothing differs
     */
    static List<TimetableChange> of(SavedTimetable timetable, TodaysData today) {
        List<SavedLesson> lessons = timetable.getLessons();
        Set<Long> seated = lessons.stream()
                .flatMap(lesson -> lesson.getStudentIds().stream())
                .collect(Collectors.toSet());
        List<TimetableChange> changes = new ArrayList<>();
        changedStudents(today, timetable.getAnswersVersion())
                .map(ids -> new TimetableChange(ChangeReason.STUDENTS_CHANGED,
                        lessonsOf(lessons, ids), ids))
                .ifPresent(changes::add);
        lessonsWhere(lessons, ChangeReason.DURATION_CHANGED,
                lesson -> isLengthChanged(lesson, today)).ifPresent(changes::add);
        lessonsWhere(lessons, ChangeReason.OUTSIDE_WORK_HOURS,
                lesson -> !OfferedHours.covers(today.work(), lesson.getInterval()))
                .ifPresent(changes::add);
        lessonsWhere(lessons, ChangeReason.SCHOOL_OVER_LESSON,
                lesson -> today.school().stream().anyMatch(lesson.getInterval()::overlaps))
                .ifPresent(changes::add);
        nonEmpty(today.students().stream()
                .filter(student -> seated.contains(student.getId()))
                .filter(student -> !isMakeupCovered(student, today.makeup()))
                .map(Student::getId)
                .sorted()
                .toList())
                .map(ids -> new TimetableChange(ChangeReason.MAKEUP_HOURS_CHANGED, List.of(), ids))
                .ifPresent(changes::add);
        if (timetable.wishesChangedSince()) {
            changes.add(new TimetableChange(ChangeReason.WISHES_CHANGED, List.of(), List.of()));
        }
        return List.copyOf(changes);
    }

    private static Optional<List<Long>> changedStudents(TodaysData today, int answersVersion) {
        return nonEmpty(today.students().stream()
                .filter(student -> student.changedAfter(answersVersion))
                .map(Student::getId)
                .sorted()
                .toList());
    }

    private static Optional<TimetableChange> lessonsWhere(List<SavedLesson> lessons,
            ChangeReason reason, Predicate<SavedLesson> changed) {
        return nonEmpty(idsOf(lessons, changed))
                .map(ids -> new TimetableChange(reason, ids, List.of()));
    }

    private static List<Long> lessonsOf(List<SavedLesson> lessons, List<Long> studentIds) {
        return idsOf(lessons, lesson -> lesson.getStudentIds().stream()
                .anyMatch(studentIds::contains));
    }

    private static List<Long> idsOf(List<SavedLesson> lessons, Predicate<SavedLesson> which) {
        return lessons.stream().filter(which).map(SavedLesson::getId).toList();
    }

    // A lesson that lost a student (GDPR) is left out: it no longer shows its group's size,
    // and the timetable already says it needs rebuilding.
    private static boolean isLengthChanged(SavedLesson lesson, TodaysData today) {
        if (!lesson.hasAllItsSeats()) {
            return false;
        }
        WeeklyInterval time = lesson.getInterval();
        long minutes = Duration.between(time.start(), time.end()).toMinutes();
        return Optional.ofNullable(today.minutesByGroupSize().get(lesson.getStudentIds().size()))
                .filter(length -> length == minutes)
                .isEmpty();
    }

    private static boolean isMakeupCovered(Student student, List<WeeklyInterval> makeup) {
        return student.getMakeupWindows().stream()
                .allMatch(window -> OfferedHours.covers(makeup, window));
    }

    private static <T> Optional<List<T>> nonEmpty(List<T> list) {
        return list.isEmpty() ? Optional.empty() : Optional.of(list);
    }
}
