package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the teacher would like, against what the students asked for. The teacher offers Tuesday,
 * Thursday and Friday 16:00-20:00; a lesson lasts 60 minutes, 90 for two; every student takes
 * one lesson a week of one subject.
 */
class TeacherWishTest {

    private static final long GALATSI = 1L;
    private static final long KYPSELI = 2L;
    private static final WeekWindow TUESDAY = at(DayOfWeek.TUESDAY, 16, 20);
    private static final WeekWindow THURSDAY = at(DayOfWeek.THURSDAY, 16, 20);
    private static final WeekWindow FRIDAY = at(DayOfWeek.FRIDAY, 16, 20);
    private static final TeacherWish KYPSELI_ON_THURSDAY = new TeacherWish.RegionDays(KYPSELI,
            Set.of(DayOfWeek.THURSDAY));

    private final CpSatScheduler scheduler = new CpSatScheduler();

    private static WeekWindow at(DayOfWeek day, int startHour, int endHour) {
        return new WeekWindow(day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }

    private static Learner student(long id, long regionId, GroupChoice grouping,
            WeekWindow... preferences) {
        return new Learner(id, "LYK_A", false, regionId, List.of(new Course(1, 1, grouping)),
                List.of(preferences));
    }

    private static Learner alone(long id, long regionId, WeekWindow... preferences) {
        return student(id, regionId, GroupChoice.ALONE, preferences);
    }

    private static ScheduleProblem problem(Learner... learners) {
        return new ScheduleProblem(List.of(TUESDAY, THURSDAY, FRIDAY), List.of(60, 90),
                List.of(learners), new TravelMatrix(List.of(
                        new RegionTrip(GALATSI, KYPSELI, 15))));
    }

    private Schedule solve(ScheduleProblem problem, TeacherWish... wishes) {
        Schedule schedule = scheduler.schedule(problem.withWishes(List.of(wishes)));
        assertThat(schedule.provenBest()).isTrue();
        return schedule;
    }

    private static List<DayOfWeek> days(Schedule schedule) {
        return schedule.lessons().stream().map(lesson -> lesson.time().day()).toList();
    }

    @Test
    void aStudentGetsALaterChoiceWhenTheTeacherWishesAnotherDayForTheRegion() {
        ScheduleProblem problem = problem(alone(1, KYPSELI, TUESDAY, THURSDAY));

        assertThat(days(solve(problem))).containsExactly(DayOfWeek.TUESDAY);
        Schedule wished = solve(problem, KYPSELI_ON_THURSDAY);
        assertThat(days(wished)).containsExactly(DayOfWeek.THURSDAY);
        assertThat(wished.score()).isEqualTo(new Score(0, 0, 1, 0, 0));
    }

    @Test
    void theWishIsAboutThatRegionOnly() {
        Schedule schedule = solve(problem(alone(1, GALATSI, TUESDAY, THURSDAY)),
                KYPSELI_ON_THURSDAY);

        assertThat(days(schedule)).containsExactly(DayOfWeek.TUESDAY);
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 0, 0));
    }

    @Test
    void aWishIsBrokenRatherThanLeaveALessonOut() {
        Schedule schedule = solve(problem(alone(1, KYPSELI, TUESDAY)), KYPSELI_ON_THURSDAY,
                new TeacherWish.AtMostOn(DayOfWeek.TUESDAY, 0));

        assertThat(schedule.unplaced()).isEmpty();
        // Once for each wish.
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 0, 2));
    }

    /** One hour for two students: as many are left out either way, but not the same one. */
    @Test
    void whenNotEveryoneFitsAWishMayDecideWhoDoes() {
        WeekWindow oneHour = at(DayOfWeek.TUESDAY, 16, 17);
        ScheduleProblem problem = problem(alone(1, KYPSELI, oneHour), alone(2, GALATSI, oneHour));

        for (long region : List.of(KYPSELI, GALATSI)) {
            Schedule schedule = solve(problem, new TeacherWish.RegionDays(region,
                    Set.of(DayOfWeek.THURSDAY)));

            assertThat(schedule.score()).isEqualTo(new Score(1, 0, 0, 0, 0));
            assertThat(schedule.lessons()).singleElement()
                    .extracting(PlacedLesson::regionId).isNotEqualTo(region);
        }
    }

    @Test
    void aWishNeverBreaksAGroupThatAStudentAskedFor() {
        ScheduleProblem problem = problem(
                student(1, KYPSELI, GroupChoice.GROUP, TUESDAY, THURSDAY),
                student(2, KYPSELI, GroupChoice.GROUP, TUESDAY));

        Schedule schedule = solve(problem, KYPSELI_ON_THURSDAY);

        assertThat(days(schedule)).containsExactly(DayOfWeek.TUESDAY);
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 0, 1));
    }

    @Test
    void aGroupMeetsAtTheHomeWhoseRegionTheTeacherWishes() {
        ScheduleProblem problem = problem(
                student(1, KYPSELI, GroupChoice.GROUP, TUESDAY),
                student(2, GALATSI, GroupChoice.GROUP, TUESDAY));

        assertThat(solve(problem, KYPSELI_ON_THURSDAY).lessons()).singleElement()
                .extracting(PlacedLesson::regionId).isEqualTo(GALATSI);
        assertThat(solve(problem, new TeacherWish.RegionDays(GALATSI,
                Set.of(DayOfWeek.THURSDAY))).lessons()).singleElement()
                .extracting(PlacedLesson::regionId).isEqualTo(KYPSELI);
    }

    @Test
    void onlyTheLessonsAboveTheMostOfADayMoveOrCount() {
        // The third cannot come on another day; one of the first two can.
        ScheduleProblem problem = problem(
                alone(1, GALATSI, TUESDAY, THURSDAY),
                alone(2, GALATSI, TUESDAY, FRIDAY),
                alone(3, GALATSI, TUESDAY));

        assertThat(solve(problem, new TeacherWish.AtMostOn(DayOfWeek.TUESDAY, 2)).score())
                .isEqualTo(new Score(0, 0, 1, 0, 0));
        assertThat(solve(problem, new TeacherWish.AtMostOn(DayOfWeek.TUESDAY, 0)).score())
                .isEqualTo(new Score(0, 0, 2, 0, 1));
        assertThat(solve(problem, new TeacherWish.AtMostOn(DayOfWeek.TUESDAY, 3)).score())
                .isEqualTo(new Score(0, 0, 0, 0, 0));
    }

    /** At most, not at least: fewer lessons than the wish are neither counted nor added. */
    @Test
    void aDayMayHaveFewerLessonsThanTheMost() {
        Schedule schedule = solve(problem(alone(1, GALATSI, THURSDAY, TUESDAY)),
                new TeacherWish.AtMostOn(DayOfWeek.TUESDAY, 3),
                new TeacherWish.AtMostOn(DayOfWeek.THURSDAY, 3));

        assertThat(days(schedule)).containsExactly(DayOfWeek.THURSDAY);
        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 0, 0));
    }

    /**
     * With so little work the solver finds nothing by itself and starts again from the simple
     * timetable, with several workers, which need the counts of the wishes in the hint too.
     */
    @Test
    void theCountIsExactAlsoWhenTheWorkRunsOut() {
        CpSatScheduler hurried = new CpSatScheduler(0.01, 0.01, 60.0, 4, Long.MAX_VALUE);

        Schedule schedule = hurried.schedule(WeekOfFortyStudents.problem().withWishes(
                List.of(new TeacherWish.AtMostOn(DayOfWeek.THURSDAY, 1))));

        assertThat(schedule.provenBest()).isFalse();
        long onThursday = days(schedule).stream().filter(DayOfWeek.THURSDAY::equals).count();
        assertThat(schedule.score().brokenWishes()).isEqualTo(Math.max(0, onThursday - 1));
    }

    @Test
    void aWishAboutADayOrRegionWithoutLessonsIsKept() {
        Schedule schedule = solve(problem(alone(1, GALATSI, TUESDAY)), KYPSELI_ON_THURSDAY,
                new TeacherWish.AtMostOn(DayOfWeek.SUNDAY, 0));

        assertThat(schedule.score()).isEqualTo(new Score(0, 0, 0, 0, 0));
    }

    @Test
    void anAlternativeFollowsTheWishesToo() {
        ScheduleProblem problem = problem(
                alone(1, KYPSELI, TUESDAY, THURSDAY),
                alone(2, KYPSELI, TUESDAY, THURSDAY),
                alone(3, KYPSELI, TUESDAY, THURSDAY))
                .withWishes(List.of(KYPSELI_ON_THURSDAY,
                        new TeacherWish.AtMostOn(DayOfWeek.THURSDAY, 3)));
        Schedule best = scheduler.schedule(problem);

        Schedule other = scheduler.alternative(problem, List.of(best)).orElseThrow();

        assertThat(days(other)).containsOnly(DayOfWeek.THURSDAY).hasSize(3);
        assertThat(other.score().brokenWishes()).isZero();
        assertThat(other.lessons()).isNotEqualTo(best.lessons());
    }

    @Test
    void wishesStayWhenTheAdjustmentsChange() {
        ScheduleProblem problem = problem(alone(1, KYPSELI, TUESDAY, THURSDAY))
                .withWishes(List.of(KYPSELI_ON_THURSDAY)).withAdjustments(Adjustments.NONE);

        assertThat(problem.wishes()).containsExactly(KYPSELI_ON_THURSDAY);
    }

    @Test
    void aWishThatMeansNothingIsRefused() {
        Set<DayOfWeek> noDay = Set.of();

        assertThatThrownBy(() -> new TeacherWish.RegionDays(KYPSELI, noDay))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TeacherWish.AtMostOn(DayOfWeek.TUESDAY, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
