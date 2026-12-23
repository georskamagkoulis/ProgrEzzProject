package gr.skam.tutor.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import gr.skam.tutor.dto.LessonChange;
import gr.skam.tutor.dto.TeachingWeek;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.TeacherRepository;
import gr.skam.tutor.repository.WeekLessonChangeRepository;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultTeachingWeekService implements TeachingWeekService {

    private static final Comparator<TimetableLesson> WEEK_ORDER = Comparator
            .comparing(TimetableLesson::day)
            .thenComparing(TimetableLesson::start);

    private final TeacherRepository teachers;
    private final WeekLessonsReader lessons;
    private final WeekLessonChangeRepository changes;
    private final TeacherNames names;
    private final Clock clock;

    DefaultTeachingWeekService(TeacherRepository teachers, WeekLessonsReader lessons,
            WeekLessonChangeRepository changes, TeacherNames names, Clock clock) {
        this.teachers = teachers;
        this.lessons = lessons;
        this.changes = changes;
        this.names = names;
        this.clock = clock;
    }

    /** In the transaction of this call: the settings are those of {@link #week}. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TeachingWeek currentWeek(Long teacherId) {
        return week(teacherId, LocalDate.now(clock)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
    }

    /** Repeatable read: the lessons and the names come from the same moment. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TeachingWeek week(Long teacherId, LocalDate weekStart) {
        WeekDates.requireMonday(weekStart);
        List<WeekLesson> week = lessons.read(teacherId, weekStart);
        NameBook nameBook = names.of(teacherId);
        LocalDateTime now = LocalDateTime.now(clock);
        List<TimetableLesson> held = week.stream()
                .flatMap(lesson -> lesson.thisWeek().stream()
                        .map(thisWeek -> RearrangedWeeks.lesson(lesson.id(), thisWeek,
                                nameBook)))
                .sorted(WEEK_ORDER)
                .toList();
        List<TimetableLesson> notHeld = week.stream()
                .filter(lesson -> lesson.thisWeek().isEmpty())
                .map(lesson -> RearrangedWeeks.lesson(lesson.id(), lesson.usual(), nameBook))
                .toList();
        return new TeachingWeek(weekStart, held,
                timeChanges(week, lesson -> lesson.cancellations() > 0, nameBook),
                timeChanges(week, lesson -> lesson.cancellations() == 0, nameBook),
                notHeld, WeekCancellations.leftIn(week), begun(week, weekStart, now),
                week.stream().anyMatch(WeekLesson::isChanged)
                        && !isTooLateToUndo(week, weekStart, now));
    }

    @Override
    public void undo(Long teacherId, LocalDate weekStart) {
        WeekDates.requireMonday(weekStart);
        // Waits for a confirmation of the same teacher to finish, then sees what it saved.
        Teachers.lock(teachers, teacherId);
        List<WeekLesson> week = lessons.read(teacherId, weekStart);
        LocalDateTime now = LocalDateTime.now(clock);
        Problems problems = new Problems();
        if (isTooLateToUndo(week, weekStart, now)) {
            problems.add(WeekDates.WEEK_START, ProblemCode.ALREADY_BEGUN);
        }
        problems.throwIfAny();
        changes.deleteWeek(weekStart, week.stream().map(WeekLesson::id).toList());
    }

    /** The lessons of one kind held at another time than usual, in the timetable's order. */
    private static List<LessonChange> timeChanges(List<WeekLesson> week,
            Predicate<WeekLesson> kind, NameBook names) {
        return week.stream()
                .filter(WeekLesson::isChanged)
                .filter(kind)
                .flatMap(lesson -> lesson.thisWeek().stream()
                        .map(PlacedLesson::time)
                        .map(time -> new LessonChange(
                                RearrangedWeeks.lesson(lesson.id(), lesson.usual(), names),
                                time.day(), time.start(), time.end())))
                .toList();
    }

    /** The lessons held this week whose time has come. */
    private static List<Long> begun(List<WeekLesson> week, LocalDate weekStart,
            LocalDateTime now) {
        return week.stream()
                .filter(lesson -> lesson.thisWeek()
                        .filter(held -> hasBegun(held, weekStart, now))
                        .isPresent())
                .map(WeekLesson::id)
                .toList();
    }

    private static boolean hasBegun(PlacedLesson held, LocalDate weekStart, LocalDateTime now) {
        return !WeekDates.startOf(weekStart, held.time()).isAfter(now);
    }

    /** Whether the usual time of a changed lesson, or its time this week, has come. */
    private static boolean isTooLateToUndo(List<WeekLesson> week, LocalDate weekStart,
            LocalDateTime now) {
        return week.stream().anyMatch(lesson -> isChangedAndBegun(lesson, weekStart, now));
    }

    private static boolean isChangedAndBegun(WeekLesson lesson, LocalDate weekStart,
            LocalDateTime now) {
        return lesson.isChanged()
                && Stream.of(Optional.of(lesson.usual()), lesson.thisWeek())
                        .flatMap(Optional::stream)
                        .anyMatch(held -> hasBegun(held, weekStart, now));
    }
}
