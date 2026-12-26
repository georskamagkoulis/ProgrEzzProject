package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Small hand-made cases whose candidates can be worked out on paper. Every case: the teacher
 * offers Tuesday 16:00-21:00, lessons last 60 minutes alone, 90 for two, 120 for three.
 */
class CandidateGeneratorTest {

    private static final long ANCIENT_GREEK = 10L;
    private static final long LATIN = 11L;
    private static final long GALATSI = 1L;
    private static final long PATISIA = 2L;
    private static final String LYK_C = "LYK_C";
    private static final List<Integer> UP_TO_THREE = List.of(60, 90, 120);
    private static final List<WeekWindow> TUESDAY_EVENING = List.of(tuesday("16:00", "21:00"));

    private static WeekWindow tuesday(String start, String end) {
        return new WeekWindow(DayOfWeek.TUESDAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static Learner learner(long id, String cohort, long regionId, GroupChoice grouping,
            WeekWindow... preferences) {
        return new Learner(id, cohort, LYK_C.equals(cohort), regionId,
                List.of(new Course(ANCIENT_GREEK, 1, grouping)), List.of(preferences));
    }

    private static List<Candidate> generate(List<WeekWindow> offered, List<Integer> minutes,
            Learner... learners) {
        TravelMatrix travel = new TravelMatrix(List.of(new RegionTrip(GALATSI, PATISIA, 15)));
        return CandidateGenerator.generate(
                new ScheduleProblem(offered, minutes, List.of(learners), travel),
                LessonStarts.ALL, Long.MAX_VALUE).orElseThrow();
    }

    private static List<Candidate> ofSize(List<Candidate> candidates, int groupSize) {
        return candidates.stream().filter(c -> c.groupSize() == groupSize).toList();
    }

    @Test
    void lessonsStartOnlyOnTheHourOrHalfHour() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "17:30")));

        assertThat(candidates)
                .extracting(Candidate::start, Candidate::end)
                .containsExactly(
                        tuple(LocalTime.of(16, 0), LocalTime.of(17, 0)),
                        tuple(LocalTime.of(16, 30), LocalTime.of(17, 30)));
    }

    @Test
    void aPreferenceFromAQuarterPastStartsItsLessonsAtHalfPast() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:15", "17:45")));

        assertThat(candidates)
                .extracting(Candidate::day, Candidate::start, Candidate::end,
                        Candidate::groupSize, Candidate::regionId, Candidate::fittingLearnerIds)
                .containsExactly(tuple(DayOfWeek.TUESDAY, LocalTime.of(16, 30),
                        LocalTime.of(17, 30), 1, GALATSI, List.of(1L)));
    }

    @Test
    void aLessonNeverStartsBeforeTheOfferedHours() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("15:00", "17:00")));

        assertThat(candidates).extracting(Candidate::start).containsExactly(LocalTime.of(16, 0));
    }

    @Test
    void aLessonNeverRunsIntoTheTutoringSchool() {
        // Offered 16:00-18:00 and 19:00-21:00: the school takes 18:00-19:00.
        List<WeekWindow> withSchool = List.of(tuesday("16:00", "18:00"),
                tuesday("19:00", "21:00"));

        List<Candidate> candidates = generate(withSchool, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("17:00", "20:00")));

        assertThat(candidates).extracting(Candidate::start)
                .containsExactly(LocalTime.of(17, 0), LocalTime.of(19, 0));
    }

    @Test
    void twoStudentsOfOneCohortMayShareALessonAtEitherHome() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "17:30")),
                learner(2, LYK_C, PATISIA, GroupChoice.GROUP, tuesday("16:00", "17:30")));

        // A pair needs 90 minutes, so only 16:00 fits; the lesson may be hosted by either.
        assertThat(ofSize(candidates, 2))
                .extracting(Candidate::start, Candidate::regionId, Candidate::fittingLearnerIds)
                .containsExactly(tuple(LocalTime.of(16, 0), GALATSI, List.of(1L, 2L)),
                        tuple(LocalTime.of(16, 0), PATISIA, List.of(1L, 2L)));
    }

    @Test
    void aLessonAloneTakesPlaceOnlyAtTheStudentsOwnHome() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "17:00")),
                learner(2, LYK_C, PATISIA, GroupChoice.EITHER, tuesday("16:00", "17:00")));

        // Never "student 2 alone, in Galatsi": nobody in that lesson lives there.
        assertThat(ofSize(candidates, 1))
                .extracting(Candidate::regionId, Candidate::fittingLearnerIds)
                .containsExactly(tuple(GALATSI, List.of(1L)), tuple(PATISIA, List.of(2L)));
    }

    @Test
    void studentsOfDifferentGradesNeverShareALesson() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "17:30")),
                learner(2, "GYM_B", GALATSI, GroupChoice.EITHER, tuesday("16:00", "17:30")));

        assertThat(ofSize(candidates, 2)).isEmpty();
        assertThat(candidates).allSatisfy(
                candidate -> assertThat(candidate.fittingLearnerIds()).hasSize(1));
    }

    @Test
    void studentsOfDifferentSubjectsNeverShareALesson() {
        Learner latin = new Learner(2, LYK_C, true, GALATSI,
                List.of(new Course(LATIN, 1, GroupChoice.EITHER)),
                List.of(tuesday("16:00", "17:30")));

        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "17:30")),
                latin);

        assertThat(ofSize(candidates, 2)).isEmpty();
        assertThat(candidates).extracting(Candidate::subjectId)
                .containsOnly(ANCIENT_GREEK, LATIN);
    }

    @Test
    void aStudentWhoWantsToBeAloneIsNeverInAGroup() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.ALONE, tuesday("16:00", "18:00")),
                learner(2, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "18:00")),
                learner(3, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "18:00")));

        assertThat(ofSize(candidates, 2)).isNotEmpty().allSatisfy(candidate -> assertThat(
                candidate.fittingLearnerIds()).containsExactly(2L, 3L));
        // Three students would need all three, and one of them wants to be alone.
        assertThat(ofSize(candidates, 3)).isEmpty();
    }

    @Test
    void groupsAreNoLargerThanTheTeachersLongestRule() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, List.of(60, 90),
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "18:00")),
                learner(2, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "18:00")),
                learner(3, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "18:00")));

        assertThat(candidates).extracting(Candidate::groupSize).containsOnly(1, 2);
    }

    @Test
    void onlyStudentsWhoseWholeLessonFitsMayJoin() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:00", "18:00")),
                learner(2, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("17:00", "19:00")));

        // They overlap for one hour, too short for a 90-minute pair.
        assertThat(ofSize(candidates, 2)).isEmpty();
        assertThat(candidates)
                .filteredOn(candidate -> candidate.start().equals(LocalTime.of(17, 0)))
                .extracting(Candidate::fittingLearnerIds)
                .containsExactly(List.of(1L, 2L));
        assertThat(candidates)
                .filteredOn(candidate -> candidate.start().equals(LocalTime.of(16, 0)))
                .extracting(Candidate::fittingLearnerIds)
                .containsExactly(List.of(1L));
    }

    @Test
    void theSameProblemAlwaysGivesTheSameListWhateverTheOrderOfStudents() {
        Learner one = learner(1, LYK_C, PATISIA, GroupChoice.EITHER, tuesday("16:00", "18:00"));
        Learner two = learner(2, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("16:30", "18:30"));

        assertThat(generate(TUESDAY_EVENING, UP_TO_THREE, two, one))
                .isEqualTo(generate(TUESDAY_EVENING, UP_TO_THREE, one, two));
    }

    @Test
    void noPreferenceInsideTheOfferedHoursMeansNoCandidates() {
        List<Candidate> candidates = generate(TUESDAY_EVENING, UP_TO_THREE,
                learner(1, LYK_C, GALATSI, GroupChoice.EITHER, tuesday("10:00", "12:00")));

        assertThat(candidates).isEmpty();
    }
}
