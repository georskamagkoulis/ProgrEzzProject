package gr.skam.tutor.engine;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A realistic, fixed week: forty students, five grades, four subjects, five regions, and
 * offered hours shaped like a tutor's week (afternoons Monday to Friday around the tutoring
 * school, Saturday noon), and the school itself on the route, in region 3; written out here
 * rather than read from the dev data.
 * Built by formula from each student's id, never at random, so it is the same in every run.
 *
 * <p>Too crowded for everyone: the best timetable leaves lessons out, and the solver needs
 * real work to prove anything beyond the first weight.
 */
final class WeekOfFortyStudents {

    private static final int STUDENTS = 40;
    private static final int REGIONS = 5;
    private static final int SUBJECTS = 4;
    private static final long SCHOOL_REGION = 3;
    private static final DayOfWeek[] DAYS = {DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY};
    private static final String[] GRADES = {"GYM_C", "LYK_A", "LYK_B", "LYK_C", "LYK_B"};
    private static final GroupChoice[] CHOICES = {
        GroupChoice.EITHER, GroupChoice.GROUP, GroupChoice.ALONE};

    private WeekOfFortyStudents() {
        // Fixture only.
    }

    static ScheduleProblem problem() {
        List<WeekWindow> offered = List.of(
                window(DayOfWeek.MONDAY, 15, 17), window(DayOfWeek.MONDAY, 19, 21),
                window(DayOfWeek.TUESDAY, 15, 21),
                window(DayOfWeek.WEDNESDAY, 15, 17), window(DayOfWeek.WEDNESDAY, 20, 21),
                window(DayOfWeek.THURSDAY, 15, 21), window(DayOfWeek.FRIDAY, 15, 20),
                window(DayOfWeek.SATURDAY, 12, 14));
        List<Learner> learners = new ArrayList<>();
        for (int id = 1; id <= STUDENTS; id++) {
            learners.add(student(id));
        }
        List<RegionTrip> trips = new ArrayList<>();
        for (long from = 1; from <= REGIONS; from++) {
            for (long to = from + 1; to <= REGIONS; to++) {
                trips.add(new RegionTrip(from, to, (int) (5 + 5 * (to - from))));
            }
        }
        School school = new School(SCHOOL_REGION, List.of(window(DayOfWeek.MONDAY, 17, 19),
                window(DayOfWeek.WEDNESDAY, 17, 20), window(DayOfWeek.SATURDAY, 10, 12)));
        return new ScheduleProblem(offered, List.of(60, 90, 120), learners,
                new TravelMatrix(trips), Optional.of(school));
    }

    /**
     * Every fourth student takes two lessons a week of the main subject; every third also takes
     * a second subject; three preferences on days two apart, two or three hours long.
     */
    private static Learner student(int id) {
        List<Course> courses = new ArrayList<>();
        courses.add(new Course(1 + id % SUBJECTS, id % 4 == 0 ? 2 : 1, CHOICES[id % 3]));
        if (id % 3 == 0) {
            courses.add(new Course(1 + (id + 1) % SUBJECTS, 1, CHOICES[(id + 1) % 3]));
        }
        List<WeekWindow> preferences = new ArrayList<>();
        for (int choice = 0; choice < 3; choice++) {
            DayOfWeek day = DAYS[(id + 2 * choice) % DAYS.length];
            int start = 15 + (id + choice) % 4;
            preferences.add(day == DayOfWeek.SATURDAY
                    ? window(day, 10, 14)
                    : window(day, start, Math.min(21, start + 2 + id % 2)));
        }
        String grade = GRADES[id % GRADES.length];
        return new Learner(id, grade, "LYK_C".equals(grade), 1 + id % REGIONS, courses,
                preferences);
    }

    private static WeekWindow window(DayOfWeek day, int startHour, int endHour) {
        return new WeekWindow(day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }
}
