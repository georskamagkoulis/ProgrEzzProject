package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.ortools.Loader;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** The timetable the solver starts from when it finds none by itself, and that second try. */
class SimpleTimetableTest {

    private static final long SUBJECT = 10L;
    private static final long HERE = 1L;
    private static final long FAR = 2L;
    private static final int TRIP_MINUTES = 60;
    /**
     * Too little for a first timetable of forty students, enough to start from a simple one. A
     * new OR-Tools version, or another platform, may need another number.
     */
    private static final double LITTLE_WORK = 0.01;

    private static final String SECOND_TRY = "starting again from a simple one";

    private static WeekWindow tuesday(String start, String end) {
        return new WeekWindow(DayOfWeek.TUESDAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static Learner learner(long id, long region, int lessons, WeekWindow... times) {
        return new Learner(id, "LYK_B", false, region,
                List.of(new Course(SUBJECT, lessons, GroupChoice.EITHER)), List.of(times));
    }

    private static ScheduleProblem problem(List<Integer> minutes, Optional<School> school,
            WeekWindow offered, Learner... learners) {
        return new ScheduleProblem(List.of(offered), minutes, List.of(learners),
                new TravelMatrix(List.of(new RegionTrip(HERE, FAR, TRIP_MINUTES))), school);
    }

    /** The lessons, as "start: students", after checking that the model accepts them all. */
    private static List<String> made(ScheduleProblem problem) {
        Loader.loadNativeLibraries();
        CpModel model = new CpModel();
        TimetableModel timetable = new TimetableModel(problem,
                LessonOptions.within(problem, List.of(), 100_000).candidates(), model);
        LockedLessons.Outcome locks = LockedLessons.addTo(model, timetable, problem);
        ForbiddenTimes.addTo(model, timetable, problem.adjustments().forbidden());
        TravelRoutes.of(model, timetable, problem);

        Map<TimetableModel.Option, Set<Long>> simple = SimpleTimetable.of(problem, timetable,
                locks.kept());

        for (TimetableModel.Option option : timetable.options()) {
            Set<Long> students = simple.getOrDefault(option, Set.of());
            model.addEquality(option.happens(), students.isEmpty() ? 0 : 1);
            option.seats().forEach((id, seat) -> model.addEquality(seat,
                    students.contains(id) ? 1 : 0));
        }
        assertThat(new CpSolver().solve(model)).isEqualTo(CpSolverStatus.OPTIMAL);
        return simple.entrySet().stream()
                .map(lesson -> lesson.getKey().candidate().start() + ": "
                        + lesson.getValue().stream().sorted().toList())
                .toList();
    }

    @Test
    void theLargestGroupComesFirst() {
        WeekWindow evening = tuesday("16:00", "19:00");

        assertThat(made(problem(List.of(60, 90), Optional.empty(), evening,
                learner(1, HERE, 1, evening), learner(2, HERE, 1, evening),
                learner(3, HERE, 1, evening)))).containsExactly("16:00: [1, 2]", "17:30: [3]");
    }

    /** After the school only the far home is near enough: its student must be in the pair. */
    @Test
    void aGroupHasAStudentOfTheHomeItMeetsAt() {
        WeekWindow offered = tuesday("16:00", "17:30");
        School school = new School(FAR, List.of(tuesday("14:00", "16:00")));

        assertThat(made(problem(List.of(60, 90), Optional.of(school), offered,
                learner(1, HERE, 1, offered), learner(2, HERE, 1, offered),
                learner(3, FAR, 1, offered)))).containsExactly("16:00: [1, 3]");
    }

    @Test
    void thereIsTimeForTheTrips() {
        WeekWindow evening = tuesday("16:00", "20:00");

        assertThat(made(problem(List.of(60), Optional.empty(), evening,
                learner(1, HERE, 1, evening), learner(2, FAR, 1, evening))))
                .containsExactly("16:00: [1]", "18:00: [2]");
    }

    @Test
    void theTutoringSchoolIsAStopToo() {
        WeekWindow evening = tuesday("16:00", "20:00");
        School school = new School(FAR, List.of(tuesday("14:00", "16:00")));

        assertThat(made(problem(List.of(60), Optional.of(school), evening,
                learner(1, HERE, 1, evening)))).containsExactly("17:00: [1]");
    }

    /** Two lessons a week are on two days, and the week offers only one. */
    @Test
    void aStudentHasOneLessonOfASubjectADay() {
        WeekWindow evening = tuesday("16:00", "20:00");

        assertThat(made(problem(List.of(60), Optional.empty(), evening,
                learner(1, HERE, 2, evening)))).containsExactly("16:00: [1]");
    }

    @Test
    void lockedLessonsStayAndForbiddenTimesAreLeftEmpty() {
        WeekWindow evening = tuesday("16:00", "19:00");
        PlacedLesson locked = new PlacedLesson(SUBJECT, tuesday("17:00", "18:00"), 2L, HERE,
                List.of(new Seat(2L, 1)));
        ScheduleProblem problem = problem(List.of(60), Optional.empty(), evening,
                learner(1, HERE, 1, evening), learner(2, HERE, 1, evening))
                .withAdjustments(new Adjustments(List.of(new LessonLock(1L, locked)),
                        List.of(new ForbiddenTime(1L, SUBJECT, tuesday("16:00", "17:00")))));

        assertThat(made(problem)).containsExactly("17:00: [2]", "18:00: [1]");
    }

    /** Five regions, groups, several subjects and the school's hours on three days. */
    @Test
    void aWholeWeekObeysEveryRuleOfTheModel() {
        assertThat(made(WeekOfFortyStudents.problem())).hasSizeGreaterThan(10);
    }

    /**
     * With four workers, as in production: OR-Tools has crashed on a hint that was not whole,
     * and only with several. The log is the only sign that there was a second try.
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void theSolverStartsFromItWhenItFindsNoTimetable(CapturedOutput log) {
        Schedule schedule = new CpSatScheduler(LITTLE_WORK, 0.0, 60.0, 4, 100_000)
                .schedule(WeekOfFortyStudents.problem());

        assertThat(log).contains(SECOND_TRY);
        assertThat(schedule.lessons()).isNotEmpty();
        assertThat(schedule.provenBest()).isFalse();
    }

    /** On an ordinary week the simple start gives worse timetables. */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void aWeekTheSolverManagesByItselfNeverStartsFromIt(CapturedOutput log) {
        WeekWindow evening = tuesday("16:00", "19:00");

        new CpSatScheduler().schedule(problem(List.of(60), Optional.empty(), evening,
                learner(1, HERE, 1, evening)));

        assertThat(log).doesNotContain(SECOND_TRY);
    }
}
