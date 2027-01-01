package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Small timetables whose best answer can be worked out on paper. Unless a test says otherwise:
 * the teacher offers Tuesday 16:00-21:00; a lesson lasts 60 minutes alone, 90 for two and
 * 120 for three; every student takes one lesson a week of one subject; cohort LYK_C is the
 * exam year (Γ΄ Λυκείου), whose missing lessons and later choices count three times.
 */
class CpSatSchedulerTest {

    private static final long ANCIENT_GREEK = 10L;
    private static final long MATHS = 20L;
    private static final long GALATSI = 1L;
    private static final long PATISIA = 2L;
    private static final String LYK_A = "LYK_A";
    private static final String LYK_B = "LYK_B";
    private static final String LYK_C = "LYK_C";
    private static final List<Integer> UP_TO_THREE = List.of(60, 90, 120);
    private static final List<WeekWindow> TUESDAY_EVENING = List.of(tue("16:00", "21:00"));
    private static final List<WeekWindow> TUESDAY_FOUR_HOURS = List.of(tue("16:00", "20:00"));
    private static final Score PERFECT = new Score(0, 0, 0, 0, 0);

    private static WeekWindow tue(String start, String end) {
        return at(DayOfWeek.TUESDAY, start, end);
    }

    private static WeekWindow thu(String start, String end) {
        return at(DayOfWeek.THURSDAY, start, end);
    }

    private static WeekWindow at(DayOfWeek day, String start, String end) {
        return new WeekWindow(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    /** One lesson a week of Ancient Greek; LYK_C students are in the exam year. */
    private static Learner student(long id, String cohort, long regionId, GroupChoice grouping,
            WeekWindow... preferences) {
        return taking(id, cohort, regionId, new Course(ANCIENT_GREEK, 1, grouping), preferences);
    }

    private static Learner taking(long id, String cohort, long regionId, Course course,
            WeekWindow... preferences) {
        return new Learner(id, cohort, LYK_C.equals(cohort), regionId, List.of(course),
                List.of(preferences));
    }

    private static ScheduleProblem problem(List<WeekWindow> offered, List<Learner> learners) {
        TravelMatrix travel = new TravelMatrix(List.of(new RegionTrip(GALATSI, PATISIA, 15)));
        return new ScheduleProblem(offered, UP_TO_THREE, learners, travel);
    }

    private static Schedule solve(List<WeekWindow> offered, Learner... learners) {
        return new CpSatScheduler().schedule(problem(offered, List.of(learners)));
    }

    private static Schedule solve(Learner... learners) {
        return solve(TUESDAY_EVENING, learners);
    }

    private static PlacedLesson greek(WeekWindow time, long host, long regionId, Seat... seats) {
        return new PlacedLesson(ANCIENT_GREEK, time, host, regionId, List.of(seats));
    }

    private static Seat seat(long learnerId, int rank) {
        return new Seat(learnerId, rank);
    }

    private static Schedule proven(List<PlacedLesson> lessons, List<UnplacedLesson> unplaced,
            Score score) {
        return new Schedule(lessons, unplaced, score, true, List.of());
    }

    private static UnplacedLesson missingGreek(long learnerId, int missing) {
        return new UnplacedLesson(learnerId, ANCIENT_GREEK, missing);
    }

    /**
     * Checks every hard rule on a timetable whose exact lessons are not unique: inside offered
     * hours, inside one preference of each member with the reported rank, length by group
     * size, one subject and one cohort, nobody who wants to be alone in a group, host among the
     * members and living in the lesson's region, and no two lessons at once.
     */
    private static void assertObeysHardRules(ScheduleProblem problem, Schedule schedule) {
        assertThat(schedule.lessons()).allSatisfy(lesson -> {
            WeekWindow time = lesson.time();
            assertThat(problem.offeredHours()).anySatisfy(window -> assertThat(
                    window.startSlot() <= time.startSlot() && time.endSlot() <= window.endSlot())
                    .isTrue());
            assertThat((time.endSlot() - time.startSlot()) * WeekWindow.SLOT_MINUTES)
                    .isEqualTo(problem.lessonMinutes(lesson.seats().size()));
            assertThat(lesson.seats()).extracting(Seat::learnerId)
                    .contains(lesson.hostLearnerId());
            assertThat(byId(problem, lesson.hostLearnerId()).regionId())
                    .isEqualTo(lesson.regionId());
            List<Learner> members = lesson.seats().stream()
                    .map(seat -> byId(problem, seat.learnerId()))
                    .toList();
            assertThat(members).extracting(Learner::cohort).containsOnly(members.get(0).cohort());
            assertThat(members).allSatisfy(member -> assertThat(member.course(lesson.subjectId()))
                    .hasValueSatisfying(course -> assertThat(lesson.seats().size() == 1
                            || course.grouping() != GroupChoice.ALONE).isTrue()));
            assertThat(lesson.seats()).allSatisfy(seat -> assertThat(
                    byId(problem, seat.learnerId()).rankOf(time.startSlot(), time.endSlot()))
                    .hasValue(seat.preferenceRank()));
        });
        assertNoTwoLessonsAtOnce(schedule.lessons());
    }

    private static Learner byId(ScheduleProblem problem, long learnerId) {
        return problem.learners().stream()
                .filter(learner -> learner.id() == learnerId)
                .findFirst()
                .orElseThrow();
    }

    /** Every lesson overlaps itself, half-open: so each must overlap exactly one lesson. */
    private static void assertNoTwoLessonsAtOnce(List<PlacedLesson> lessons) {
        assertThat(lessons).allSatisfy(lesson -> assertThat(lessons)
                .filteredOn(other -> lesson.time().startSlot() < other.time().endSlot()
                        && other.time().startSlot() < lesson.time().endSlot())
                .hasSize(1));
    }

    /**
     * Six students competing for four offered hours, with ties everywhere: alone, group and
     * either, two regions, three cohorts, two of them in the exam year.
     */
    private static List<Learner> busyTuesday() {
        return List.of(
                student(1, LYK_B, GALATSI, GroupChoice.ALONE, tue("16:00", "20:00")),
                student(2, LYK_B, PATISIA, GroupChoice.GROUP, tue("16:00", "20:00")),
                student(3, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "20:00")),
                student(4, LYK_C, PATISIA, GroupChoice.EITHER, tue("16:00", "20:00")),
                student(5, LYK_C, GALATSI, GroupChoice.EITHER, tue("17:00", "19:00")),
                taking(6, LYK_A, PATISIA, new Course(MATHS, 1, GroupChoice.EITHER),
                        tue("16:00", "18:00"), tue("18:00", "20:00")));
    }

    @Test
    void aLoneStudentGetsTheFirstChoiceAtHome() {
        Schedule schedule = solve(student(1, LYK_B, PATISIA, GroupChoice.EITHER,
                tue("17:00", "18:00"), tue("19:00", "20:00")));

        assertThat(schedule).isEqualTo(proven(
                List.of(greek(tue("17:00", "18:00"), 1, PATISIA, seat(1, 1))), List.of(),
                PERFECT));
    }

    @Test
    void withRoomForEveryoneEachStudentGetsTheFirstChoice() {
        // Every first choice is exactly one hour, and they leave 30 minutes for the 15-minute
        // trips between Galatsi and Patisia; no two students share 90 minutes, so no pair is
        // possible either. The first choices fix the route: two trips.
        Schedule schedule = solve(
                student(1, LYK_B, GALATSI, GroupChoice.EITHER, tue("16:00", "17:00"),
                        tue("18:00", "19:00")),
                student(2, LYK_B, PATISIA, GroupChoice.EITHER, tue("17:30", "18:30"),
                        tue("16:00", "17:00")),
                student(3, LYK_B, GALATSI, GroupChoice.EITHER, tue("19:00", "20:00"),
                        tue("17:00", "18:00")));

        assertThat(schedule).isEqualTo(proven(List.of(
                greek(tue("16:00", "17:00"), 1, GALATSI, seat(1, 1)),
                greek(tue("17:30", "18:30"), 2, PATISIA, seat(2, 1)),
                greek(tue("19:00", "20:00"), 3, GALATSI, seat(3, 1))), List.of(),
                new Score(0, 0, 0, 30, 0)));
    }

    @Test
    void aLessonNeverStartsBeforeTheOfferedHours() {
        // The student could from 15:00, but the teacher only from 16:00.
        Schedule schedule = solve(student(1, LYK_B, GALATSI, GroupChoice.EITHER,
                tue("15:00", "17:00")));

        assertThat(schedule.lessons()).extracting(PlacedLesson::time)
                .containsExactly(tue("16:00", "17:00"));
    }

    @Test
    void aLessonNeverRunsIntoTheTutoringSchool() {
        // The school takes 18:00-19:00, so 17:30-19:30 holds no whole offered hour.
        List<WeekWindow> withSchool = List.of(tue("16:00", "18:00"), tue("19:00", "21:00"));

        Schedule schedule = solve(withSchool,
                student(1, LYK_B, GALATSI, GroupChoice.EITHER, tue("17:30", "19:30")));

        assertThat(schedule).isEqualTo(proven(List.of(), List.of(missingGreek(1, 1)),
                new Score(1, 0, 0, 0, 0)));
    }

    @Test
    void aLessonEndingAt18AndOneStartingAt18MayFollowEachOther() {
        // Offered hours exactly two hours long: both fit only back to back.
        Schedule schedule = solve(List.of(tue("17:00", "19:00")),
                student(1, LYK_B, GALATSI, GroupChoice.ALONE, tue("17:00", "18:00")),
                student(2, LYK_B, GALATSI, GroupChoice.ALONE, tue("18:00", "19:00")));

        assertThat(schedule).isEqualTo(proven(List.of(
                greek(tue("17:00", "18:00"), 1, GALATSI, seat(1, 1)),
                greek(tue("18:00", "19:00"), 2, GALATSI, seat(2, 1))), List.of(), PERFECT));
    }

    @Test
    void theExamYearStudentWinsTheOnlySlot() {
        // One offered hour, two students of different grades: leaving out the exam-year
        // student would cost 3, leaving out the other costs 1.
        Schedule schedule = solve(List.of(tue("16:00", "17:00")),
                student(1, LYK_B, GALATSI, GroupChoice.EITHER, tue("16:00", "17:00")),
                student(2, LYK_C, PATISIA, GroupChoice.EITHER, tue("16:00", "17:00")));

        assertThat(schedule).isEqualTo(proven(
                List.of(greek(tue("16:00", "17:00"), 2, PATISIA, seat(2, 1))),
                List.of(missingGreek(1, 1)), new Score(1, 0, 0, 0, 0)));
    }

    @Test
    void theExamYearStudentGetsTheContestedFirstChoice() {
        // Both want 16:00 first and 17:30 second (time for the trip). Student 1 second costs 1,
        // student 2 second costs 3.
        Schedule schedule = solve(
                student(1, LYK_B, GALATSI, GroupChoice.EITHER, tue("16:00", "17:00"),
                        tue("17:30", "18:30")),
                student(2, LYK_C, PATISIA, GroupChoice.EITHER, tue("16:00", "17:00"),
                        tue("17:30", "18:30")));

        assertThat(schedule).isEqualTo(proven(List.of(
                greek(tue("16:00", "17:00"), 2, PATISIA, seat(2, 1)),
                greek(tue("17:30", "18:30"), 1, GALATSI, seat(1, 2))), List.of(),
                new Score(0, 0, 1, 15, 0)));
    }

    @Test
    void aBetterPreferenceNeverCostsAMissingLesson() {
        // Student 2 can only make 16:00. Giving it to exam-year student 1 would save a
        // preference cost of 3 at the price of one missing lesson (cost 1): a plain weighted
        // sum would take that deal, the strict order of weights must not.
        Schedule schedule = solve(
                student(1, LYK_C, GALATSI, GroupChoice.EITHER, tue("16:00", "17:00"),
                        tue("17:30", "18:30")),
                student(2, LYK_B, PATISIA, GroupChoice.EITHER, tue("16:00", "17:00")));

        assertThat(schedule).isEqualTo(proven(List.of(
                greek(tue("16:00", "17:00"), 2, PATISIA, seat(2, 1)),
                greek(tue("17:30", "18:30"), 1, GALATSI, seat(1, 2))), List.of(),
                new Score(0, 0, 3, 15, 0)));
    }

    @Test
    void noFittingHoursLeaveEveryLessonUnplacedWithExamYearCountedThreeTimes() {
        // Both students can only make the morning. Missing: 2 lessons x 3 + 1 lesson x 1 = 7.
        Learner examYearTwiceAWeek = taking(1, LYK_C, GALATSI,
                new Course(ANCIENT_GREEK, 2, GroupChoice.EITHER), tue("10:00", "12:00"));

        Schedule schedule = solve(examYearTwiceAWeek,
                student(2, LYK_B, PATISIA, GroupChoice.EITHER, tue("10:00", "12:00")));

        assertThat(schedule).isEqualTo(proven(List.of(),
                List.of(missingGreek(1, 2), missingGreek(2, 1)), new Score(7, 0, 0, 0, 0)));
    }

    @Test
    void noStudentsGiveAnEmptyPerfectTimetable() {
        Schedule schedule = solve();

        assertThat(schedule).isEqualTo(proven(List.of(), List.of(), PERFECT));
    }

    @Test
    void aGroupPairIsPlacedTogetherAtTheirSharedSecondChoice() {
        // Each alone at the first choice: grouping cost 2. Together at 18:00-19:30, the only
        // 90 minutes they share: grouping cost 0, preference cost 1 + 1. Grouping comes first.
        Schedule schedule = solve(
                student(1, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "17:00"),
                        tue("18:00", "19:30")),
                student(2, LYK_B, GALATSI, GroupChoice.GROUP, tue("17:00", "18:00"),
                        tue("18:00", "19:30")));

        assertThat(schedule).isEqualTo(proven(
                List.of(greek(tue("18:00", "19:30"), 1, GALATSI, seat(1, 2), seat(2, 2))),
                List.of(), new Score(0, 0, 2, 0, 0)));
    }

    @Test
    void studentsHappyEitherWayKeepTheirFirstChoicesAlone() {
        // The same hours as the group pair above, but with no wish to be together a shared
        // lesson only costs preference.
        Schedule schedule = solve(
                student(1, LYK_B, GALATSI, GroupChoice.EITHER, tue("16:00", "17:00"),
                        tue("18:00", "19:30")),
                student(2, LYK_B, GALATSI, GroupChoice.EITHER, tue("17:00", "18:00"),
                        tue("18:00", "19:30")));

        assertThat(schedule).isEqualTo(proven(List.of(
                greek(tue("16:00", "17:00"), 1, GALATSI, seat(1, 1)),
                greek(tue("17:00", "18:00"), 2, GALATSI, seat(2, 1))), List.of(), PERFECT));
    }

    @Test
    void aGroupOfThreeGetsTheLongerLessonForThree() {
        // 120 minutes for three fill 16:00-18:00 exactly; a pair (90) and one alone (60) would
        // not fit together and would leave a group student alone.
        Schedule schedule = solve(
                student(1, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "18:00")),
                student(2, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "18:00")),
                student(3, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "18:00")));

        assertThat(schedule).isEqualTo(proven(List.of(greek(tue("16:00", "18:00"), 1, GALATSI,
                seat(1, 1), seat(2, 1), seat(3, 1))), List.of(), PERFECT));
    }

    @Test
    void aStudentWhoWantsToBeAloneIsNeverPutInAGroup() {
        ScheduleProblem problem = problem(TUESDAY_EVENING, List.of(
                student(1, LYK_B, GALATSI, GroupChoice.ALONE, tue("16:00", "18:00")),
                student(2, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "18:00"))));

        Schedule schedule = new CpSatScheduler().schedule(problem);

        // Student 2 has nobody else to share with, so stays alone at a cost of 1.
        assertThat(schedule.lessons()).hasSize(2)
                .allSatisfy(lesson -> assertThat(lesson.seats()).hasSize(1));
        assertThat(schedule.score()).isEqualTo(new Score(0, 1, 0, 0, 0));
        assertObeysHardRules(problem, schedule);
    }

    @Test
    void studentsOfDifferentGradesAreNeverGrouped() {
        Schedule schedule = solve(
                student(1, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "19:00")),
                student(2, LYK_A, GALATSI, GroupChoice.GROUP, tue("16:00", "19:00")));

        assertThat(schedule.lessons()).hasSize(2)
                .allSatisfy(lesson -> assertThat(lesson.seats()).hasSize(1));
        assertThat(schedule.score()).isEqualTo(new Score(0, 2, 0, 0, 0));
    }

    @Test
    void studentsOfDifferentSubjectsAreNeverGrouped() {
        Schedule schedule = solve(
                student(1, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "19:00")),
                taking(2, LYK_B, GALATSI, new Course(MATHS, 1, GroupChoice.GROUP),
                        tue("16:00", "19:00")));

        assertThat(schedule.lessons()).extracting(PlacedLesson::subjectId)
                .containsExactlyInAnyOrder(ANCIENT_GREEK, MATHS);
        assertThat(schedule.score().groupingCost()).isEqualTo(2);
    }

    @Test
    void aGroupMeetsAtTheHomeOfOneOfItsMembers() {
        // Either home would do until travel is minimized, so only the rule is checked.
        ScheduleProblem problem = problem(TUESDAY_EVENING, List.of(
                student(1, LYK_B, GALATSI, GroupChoice.GROUP, tue("16:00", "17:30")),
                student(2, LYK_B, PATISIA, GroupChoice.GROUP, tue("16:00", "17:30"))));

        Schedule schedule = new CpSatScheduler().schedule(problem);

        assertThat(schedule.lessons()).singleElement().satisfies(lesson -> {
            assertThat(lesson.time()).isEqualTo(tue("16:00", "17:30"));
            assertThat(lesson.seats()).containsExactly(seat(1, 1), seat(2, 1));
        });
        assertThat(schedule.score()).isEqualTo(PERFECT);
        assertObeysHardRules(problem, schedule);
    }

    @Test
    void twoLessonsOfOneSubjectFallOnDifferentDays() {
        // Tuesday 16:00 and 17:00 would cost 1, but both are on one day. Best on two days:
        // Tuesday 16:00 (first choice) and Thursday 17:00 (third), cost 0 + 2.
        Learner twiceAWeek = taking(1, LYK_B, GALATSI,
                new Course(ANCIENT_GREEK, 2, GroupChoice.EITHER),
                tue("16:00", "17:00"), tue("17:00", "18:00"), thu("17:00", "18:00"));

        Schedule schedule = solve(List.of(tue("16:00", "21:00"), thu("16:00", "21:00")),
                twiceAWeek);

        assertThat(schedule).isEqualTo(proven(List.of(
                greek(tue("16:00", "17:00"), 1, GALATSI, seat(1, 1)),
                greek(thu("17:00", "18:00"), 1, GALATSI, seat(1, 3))), List.of(),
                new Score(0, 0, 2, 0, 0)));
    }

    @Test
    void whenOnlyOneDayFitsOnlyOneOfTwoWeeklyLessonsIsPlaced() {
        // Two hours on Tuesday would hold two lessons, but not on two days.
        Learner twiceAWeek = taking(1, LYK_B, GALATSI,
                new Course(ANCIENT_GREEK, 2, GroupChoice.EITHER), tue("16:00", "18:00"));

        Schedule schedule = solve(twiceAWeek);

        assertThat(schedule.lessons()).hasSize(1);
        assertThat(schedule.unplaced()).containsExactly(missingGreek(1, 1));
        assertThat(schedule.score()).isEqualTo(new Score(1, 0, 0, 0, 0));
    }

    @Test
    void aStudentNeverGetsMoreLessonsThanAsked() {
        Schedule schedule = solve(List.of(tue("16:00", "21:00"), thu("16:00", "21:00")),
                student(1, LYK_B, GALATSI, GroupChoice.EITHER, tue("16:00", "17:00"),
                        thu("16:00", "17:00")));

        assertThat(schedule).isEqualTo(proven(
                List.of(greek(tue("16:00", "17:00"), 1, GALATSI, seat(1, 1))), List.of(),
                PERFECT));
    }

    @Test
    void theTeacherNeverGivesTwoLessonsAtOnceInABusyWeek() {
        ScheduleProblem problem = problem(TUESDAY_FOUR_HOURS, busyTuesday());

        Schedule schedule = new CpSatScheduler().schedule(problem);

        // Two pairs and one lesson alone fill all four hours (see the next test), so the check
        // below really compares lessons that compete for the same time.
        assertThat(schedule.lessons()).hasSize(3);
        assertObeysHardRules(problem, schedule);
    }

    @Test
    void aBusyWeekPlacesAsManyLessonsAsFitAndLeavesOutNoExamYearStudent() {
        // At best 60 (1) + 90 (2 and 3) + 90 (4 and 5) + 60 (6) = 300 minutes, but only 240
        // are offered: at least one lesson is missing. Without student 1 (or 6) the rest fit,
        // e.g. 6 at 16:00, 4 and 5 at 17:00-18:30, 2 and 3 at 18:30-20:00: cost 1. Leaving
        // out an exam-year student would cost 3.
        Schedule schedule = new CpSatScheduler().schedule(
                problem(TUESDAY_FOUR_HOURS, busyTuesday()));

        assertThat(schedule.score().placementCost()).isEqualTo(1);
        assertThat(schedule.unplaced()).singleElement()
                .satisfies(missing -> assertThat(missing.learnerId()).isNotIn(4L, 5L));
        assertThat(schedule.provenBest()).isTrue();
    }

    @Test
    void theSameProblemGivesTheSameTimetableEveryTime() {
        ScheduleProblem problem = problem(TUESDAY_FOUR_HOURS, busyTuesday());

        Schedule first = new CpSatScheduler().schedule(problem);
        Schedule second = new CpSatScheduler().schedule(problem);

        assertThat(second).isEqualTo(first);
    }

    @Test
    void theOrderInWhichStudentsAreGivenDoesNotChangeTheTimetable() {
        // Students 1 and 6 tie for the one missing lesson, so the order must not decide it.
        List<Learner> learners = busyTuesday();

        Schedule inOrder = new CpSatScheduler().schedule(problem(TUESDAY_FOUR_HOURS, learners));
        Schedule inReverse = new CpSatScheduler().schedule(
                problem(TUESDAY_FOUR_HOURS, learners.reversed()));

        assertThat(inReverse).isEqualTo(inOrder);
    }
}
