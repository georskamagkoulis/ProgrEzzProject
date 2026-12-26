package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.LongStream;

import com.google.ortools.Loader;
import com.google.ortools.sat.CpModel;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What a build does with a week of too many options. The small cases: Tuesday 16:00-21:00,
 * lessons of 60 minutes, one student at a time, everyone in one region.
 */
class LessonOptionsTest {

    private static final long SUBJECT = 10L;
    private static final long REGION = 1L;
    private static final long NO_LIMIT = Long.MAX_VALUE;
    private static final WeekWindow EVENING = tuesday("16:00", "21:00");

    private static WeekWindow tuesday(String start, String end) {
        return new WeekWindow(DayOfWeek.TUESDAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static Learner learner(long id, WeekWindow... preferences) {
        return new Learner(id, "LYK_B", false, REGION,
                List.of(new Course(SUBJECT, 1, GroupChoice.EITHER)), List.of(preferences));
    }

    private static ScheduleProblem problem(Learner... learners) {
        return new ScheduleProblem(List.of(EVENING), List.of(60), List.of(learners),
                new TravelMatrix(List.of()));
    }

    private static List<LocalTime> starts(LessonOptions options) {
        return options.candidates().stream().map(Candidate::start).toList();
    }

    private static List<LocalTime> onTheHour(ScheduleProblem problem) {
        return CandidateGenerator.generate(problem, LessonStarts.onTheHourAnd(Set.of()), NO_LIMIT)
                .orElseThrow().stream().map(Candidate::start).toList();
    }

    private static LocalTime at(String time) {
        return LocalTime.parse(time);
    }

    /**
     * Two hours hold lessons at 16:00, 16:30 and 17:00: three lessons with a seat each (6), a
     * trip from and to home each (6), and one lesson after another only 16:00 to 17:00 (1).
     */
    @Test
    void theSizeCountsLessonsSeatsAndTrips() {
        ScheduleProblem problem = problem(learner(1, tuesday("16:00", "18:00")));
        List<Candidate> lessons = LessonOptions.within(problem, List.of(), NO_LIMIT).candidates();

        assertThat(ModelSize.of(lessons, problem.travel())).isEqualTo(13);
        assertThat(ModelSize.of(List.of(), problem.travel())).isZero();
    }

    /** The count and the model must not drift apart: the limit guards what is really built. */
    @Test
    void theSizeIsTheNumberOfVariablesOfTheModelWithoutASchool() {
        Loader.loadNativeLibraries();
        ScheduleProblem forty = WeekOfFortyStudents.problem();
        ScheduleProblem problem = new ScheduleProblem(forty.offeredHours(),
                forty.lessonMinutesByGroupSize(), forty.learners(), forty.travel());
        List<Candidate> lessons = LessonOptions.within(problem, List.of(), NO_LIMIT).candidates();
        CpModel model = new CpModel();

        TravelRoutes.of(model, new TimetableModel(problem, lessons, model), problem);

        // Not counted: one variable a day for a day without lessons.
        long days = lessons.stream().map(Candidate::day).distinct().count();
        assertThat(model.getBuilder().getVariablesList().stream()
                .filter(variable -> !variable.getName().isEmpty()).count())
                .isEqualTo(ModelSize.of(lessons, problem.travel()) + days);
    }

    @Test
    void aWeekWithinTheLimitKeepsEveryStart() {
        ScheduleProblem problem = problem(learner(1, tuesday("16:00", "18:00")));

        LessonOptions exactlyFits = LessonOptions.within(problem, List.of(), 13);

        assertThat(exactlyFits.complete()).isTrue();
        assertThat(starts(exactlyFits)).containsExactly(at("16:00"), at("16:30"), at("17:00"));
    }

    @Test
    void overTheLimitLessonsStartOnTheHour() {
        ScheduleProblem problem = problem(learner(1, tuesday("16:00", "18:00")));

        LessonOptions options = LessonOptions.within(problem, List.of(), 12);

        assertThat(options.complete()).isFalse();
        assertThat(starts(options)).containsExactly(at("16:00"), at("17:00"));
    }

    /** The lessons alone may pass the limit, before any trip is counted. */
    @Test
    void stillTooManyOnTheHourIsRefused() {
        ScheduleProblem problem = problem(learner(1, tuesday("16:00", "18:00")));

        assertThatThrownBy(() -> LessonOptions.within(problem, List.of(), 8))
                .isInstanceOf(TooManyOptionsException.class);
        assertThatThrownBy(() -> LessonOptions.within(problem, List.of(), 3))
                .isInstanceOf(TooManyOptionsException.class);
    }

    /** Otherwise the student would silently have no lesson at all. */
    @Test
    void aPreferenceWithNoStartOnTheHourKeepsItsHalfHour() {
        assertThat(onTheHour(problem(learner(1, tuesday("17:30", "18:30"),
                tuesday("19:00", "20:30"))))).containsExactly(at("17:30"), at("19:00"));
    }

    @Test
    void aLockedLessonOnTheHalfHourStaysPossible() {
        PlacedLesson locked = new PlacedLesson(SUBJECT, tuesday("16:30", "17:30"), 1L, REGION,
                List.of(new Seat(1L, 1)));
        ScheduleProblem problem = problem(learner(1, EVENING), learner(2, EVENING))
                .withAdjustments(new Adjustments(List.of(new LessonLock(1L, locked)),
                        List.of()));

        assertThat(starts(LessonOptions.within(problem, List.of(), 60)))
                .contains(at("16:30")).doesNotContain(at("17:30"));

        Schedule schedule = new CpSatScheduler(3.0, 3.0, 30.0, 1, 60).schedule(problem);
        assertThat(schedule.setAsideLocks()).isEmpty();
        assertThat(schedule.lessons()).hasSize(2)
                .anySatisfy(lesson -> assertThat(lesson.time()).isEqualTo(locked.time()));
    }

    /** 17:00 and 18:00 overlap the forbidden time; only 18:30 is left to the student. */
    @Test
    void aHalfHourStaysWhenEveryHourIsForbidden() {
        ScheduleProblem problem = problem(learner(1, tuesday("17:00", "19:30")))
                .withAdjustments(new Adjustments(List.of(), List.of(
                        new ForbiddenTime(1L, SUBJECT, tuesday("17:30", "18:30")))));

        assertThat(onTheHour(problem)).contains(at("18:30"));
    }

    /**
     * Lessons of 90 minutes from 16:00 to 19:00: two fit only at 16:00 and 17:30. Once more
     * students pass the limit, an alternative that must also place two needs that 17:30.
     */
    @Test
    void anAlternativeKeepsTheTimesOfTheEarlierTimetable() {
        WeekWindow three = tuesday("16:00", "19:00");
        ScheduleProblem two = ninetyMinutes(three, learner(1, three), learner(2, three));
        ScheduleProblem four = ninetyMinutes(three, learner(1, three), learner(2, three),
                learner(3, three), learner(4, three));
        Schedule best = new CpSatScheduler().schedule(two);
        assertThat(best.lessons()).hasSize(2);
        long all = ModelSize.of(LessonOptions.within(four, List.of(), NO_LIMIT).candidates(),
                four.travel());

        LessonOptions options = LessonOptions.within(four, List.of(best), all - 1);

        assertThat(options.complete()).isFalse();
        assertThat(starts(options)).containsExactly(at("16:00"), at("17:00"), at("17:30"));
        assertThat(new CpSatScheduler(3.0, 3.0, 30.0, 1, all - 1).alternative(four,
                List.of(best))).hasValueSatisfying(found -> {
                    assertThat(found.lessons()).hasSize(2);
                    assertThat(found.provenBest()).isFalse();
                });
    }

    private static ScheduleProblem ninetyMinutes(WeekWindow offered, Learner... learners) {
        return new ScheduleProblem(List.of(offered), List.of(90), List.of(learners),
                new TravelMatrix(List.of()));
    }

    /** Best among fewer lessons is not the best there is. */
    @Test
    void aTimetableOfFewerStartsIsNeverProvenBest() {
        ScheduleProblem problem = problem(learner(1, tuesday("16:00", "18:00")));

        assertThat(new CpSatScheduler(3.0, 3.0, 30.0, 1, 13).schedule(problem).provenBest())
                .isTrue();
        Schedule fewerStarts = new CpSatScheduler(3.0, 3.0, 30.0, 1, 12).schedule(problem);

        assertThat(fewerStarts.provenBest()).isFalse();
        assertThat(fewerStarts.lessons()).hasSize(1);
    }

    /**
     * A hundred made-up students who can always make it: billions of trips. Refused by the
     * production limit before any of them is built, for the best timetable and an alternative.
     */
    @Test
    void aFloodedFormIsRefusedBeforeTheModelIsBuilt() {
        List<WeekWindow> allWeek = List.of(DayOfWeek.values()).stream()
                .map(day -> new WeekWindow(day, LocalTime.of(8, 0), LocalTime.of(23, 0)))
                .toList();
        List<Learner> flood = LongStream.rangeClosed(1, 100)
                .mapToObj(id -> new Learner(id, "LYK_B", false, REGION,
                        LongStream.rangeClosed(1, 5)
                                .mapToObj(k -> new Course((id + k) % 30, 1, GroupChoice.EITHER))
                                .toList(), allWeek))
                .toList();
        ScheduleProblem problem = new ScheduleProblem(allWeek, List.of(60, 90, 120), flood,
                new TravelMatrix(List.of()), Optional.empty());
        Schedule earlier = new CpSatScheduler().schedule(problem(learner(1, EVENING)));
        Scheduler scheduler = new CpSatScheduler();

        assertThatThrownBy(() -> scheduler.schedule(problem))
                .isInstanceOf(TooManyOptionsException.class);
        assertThatThrownBy(() -> scheduler.alternative(problem, List.of(earlier)))
                .isInstanceOf(TooManyOptionsException.class);
    }
}
