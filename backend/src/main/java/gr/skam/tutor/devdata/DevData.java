package gr.skam.tutor.devdata;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.DurationInput;
import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.SubjectInput;
import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.dto.TravelTimeInput;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.service.LessonSetupService;
import gr.skam.tutor.service.StudentService;
import gr.skam.tutor.service.TeacherService;
import gr.skam.tutor.service.TravelService;
import gr.skam.tutor.service.WeekService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * One realistic teacher with eight students, for local runs and, from stage 2, for trying
 * the engine by hand.
 *
 * <p>Everything goes through the real services, so the data passes exactly the checks a
 * teacher's own data would, and the readiness report for this teacher is clean. If a rule
 * changes and this data stops fitting, the dev profile fails to start, which is the signal to
 * update this class.
 *
 * <p>The week of a teacher of Greek and Classics who also works at a tutoring school:
 * <ul>
 *   <li>Working hours: Monday to Thursday 15:00-21:00, Friday 15:00-20:00, Saturday
 *       10:00-14:00.</li>
 *   <li>Tutoring school (blocked): Monday 17:00-19:00, Wednesday 17:00-20:00, Saturday
 *       10:00-12:00.</li>
 *   <li>Spare hours for cancelled lessons: Sunday 11:00-13:00.</li>
 *   <li>Lessons: 60 minutes alone, 90 for two, 120 for three.</li>
 * </ul>
 * The students live in five neighbouring regions, every pair of which has a travel time. Four
 * are in the last year of upper high school (Γ΄ Λυκείου), so the third weight matters, and
 * some want the same subject at the same hours, so groups are possible.
 *
 * <p>All names are made up. Emails use {@code example.com}, a domain reserved for examples,
 * so a mail sent by mistake from stage 6 onward reaches nobody.
 */
@Component
@Profile("dev")
class DevData {

    /** The dev teacher's login email, the way to find the teacher after loading. */
    static final String TEACHER_EMAIL = "dev.teacher@example.com";

    private static final String ANCIENT_GREEK = "Αρχαία";
    private static final String MODERN_GREEK = "Νεοελληνική Γλώσσα";
    private static final String LATIN = "Λατινικά";
    private static final String HISTORY = "Ιστορία";

    private static final String GALATSI = "Γαλάτσι";
    private static final String PATISIA = "Πατήσια";
    private static final String KYPSELI = "Κυψέλη";
    private static final String NEA_IONIA = "Νέα Ιωνία";
    private static final String NEO_IRAKLEIO = "Νέο Ηράκλειο";

    /** Average minutes by car between the regions, every pair once. */
    private static final List<Trip> TRIPS = List.of(
            new Trip(GALATSI, PATISIA, 15),
            new Trip(GALATSI, KYPSELI, 20),
            new Trip(GALATSI, NEA_IONIA, 15),
            new Trip(GALATSI, NEO_IRAKLEIO, 20),
            new Trip(PATISIA, KYPSELI, 10),
            new Trip(PATISIA, NEA_IONIA, 15),
            new Trip(PATISIA, NEO_IRAKLEIO, 20),
            new Trip(KYPSELI, NEA_IONIA, 20),
            new Trip(KYPSELI, NEO_IRAKLEIO, 25),
            new Trip(NEA_IONIA, NEO_IRAKLEIO, 10));

    /**
     * The students. Every preference lies inside the offered hours (working minus blocked)
     * and lasts at least 60 minutes, the shortest lesson. The order of preferences is their
     * rank. Three students could also come on Sunday for a lesson made up.
     */
    private static final List<Pupil> PUPILS = List.of(
            new Pupil("Ελένη Αντωνίου", Grade.LYK_C, GALATSI,
                    List.of(new Takes(ANCIENT_GREEK, 2, GroupPreference.ALONE),
                            new Takes(LATIN, 1, GroupPreference.ALONE)),
                    List.of(window(DayOfWeek.TUESDAY, 15, 17),
                            window(DayOfWeek.THURSDAY, 15, 17),
                            window(DayOfWeek.MONDAY, 19, 21)),
                    List.of(window(DayOfWeek.SUNDAY, 11, 13))),
            new Pupil("Νίκος Βασιλείου", Grade.LYK_C, PATISIA,
                    List.of(new Takes(ANCIENT_GREEK, 2, GroupPreference.GROUP),
                            new Takes(MODERN_GREEK, 1, GroupPreference.EITHER)),
                    List.of(window(DayOfWeek.TUESDAY, 17, 19),
                            window(DayOfWeek.THURSDAY, 17, 19),
                            window(DayOfWeek.FRIDAY, 15, 17)),
                    List.of(window(DayOfWeek.SUNDAY, 11, 13))),
            new Pupil("Κατερίνα Γεωργίου", Grade.LYK_C, KYPSELI,
                    List.of(new Takes(ANCIENT_GREEK, 2, GroupPreference.GROUP)),
                    List.of(window(DayOfWeek.TUESDAY, 17, 19),
                            window(DayOfWeek.THURSDAY, 17, 19),
                            window(DayOfWeek.SATURDAY, 12, 14)),
                    List.of(window(DayOfWeek.SUNDAY, 11, 13))),
            new Pupil("Γιάννης Δημητρίου", Grade.LYK_B, NEA_IONIA,
                    List.of(new Takes(ANCIENT_GREEK, 1, GroupPreference.EITHER),
                            new Takes(MODERN_GREEK, 1, GroupPreference.EITHER)),
                    List.of(window(DayOfWeek.WEDNESDAY, 15, 17),
                            window(DayOfWeek.FRIDAY, 17, 19)), List.of()),
            new Pupil("Σοφία Ευαγγέλου", Grade.LYK_A, GALATSI,
                    List.of(new Takes(MODERN_GREEK, 1, GroupPreference.GROUP)),
                    List.of(window(DayOfWeek.MONDAY, 15, 17),
                            window(DayOfWeek.WEDNESDAY, 20, 21)), List.of()),
            new Pupil("Δημήτρης Ζαχαρίου", Grade.GYM_C, NEO_IRAKLEIO,
                    List.of(new Takes(MODERN_GREEK, 1, GroupPreference.GROUP)),
                    List.of(window(DayOfWeek.MONDAY, 15, 17),
                            window(DayOfWeek.THURSDAY, 19, 21)), List.of()),
            new Pupil("Μαρία Ηλιοπούλου", Grade.GYM_B, PATISIA,
                    List.of(new Takes(ANCIENT_GREEK, 1, GroupPreference.ALONE)),
                    List.of(window(DayOfWeek.FRIDAY, 17, 19),
                            window(DayOfWeek.SATURDAY, 12, 14)), List.of()),
            new Pupil("Αλέξανδρος Θεοδώρου", Grade.LYK_C, NEO_IRAKLEIO,
                    List.of(new Takes(HISTORY, 1, GroupPreference.ALONE),
                            new Takes(LATIN, 1, GroupPreference.ALONE)),
                    List.of(window(DayOfWeek.THURSDAY, 19, 21),
                            window(DayOfWeek.TUESDAY, 19, 21),
                            // Ends on the half hour: windows need not be whole hours.
                            new WindowInput(DayOfWeek.MONDAY, LocalTime.of(19, 0),
                                    LocalTime.of(20, 30))), List.of()));

    private final TeacherService teachers;
    private final WeekService weeks;
    private final LessonSetupService lessons;
    private final TravelService travel;
    private final StudentService students;

    DevData(TeacherService teachers, WeekService weeks, LessonSetupService lessons,
            TravelService travel, StudentService students) {
        this.teachers = teachers;
        this.weeks = weeks;
        this.lessons = lessons;
        this.travel = travel;
        this.students = students;
    }

    /**
     * Creates the dev teacher with their week, lessons, subjects, travel times and students.
     *
     * <p>Each service call commits on its own, as it would from the app. The call is not
     * idempotent: a second one fails because the teacher's email is taken. It is meant for a
     * fresh in-memory database, which {@link DevDataRunner} makes sure of.
     *
     * @return the new teacher's id
     * @throws gr.skam.tutor.exception.InvalidScheduleDataException if the data breaks a rule
     *         of the services, which means this class needs updating
     * @throws IllegalStateException if a region named here is missing from the database, or
     *         a student takes a subject not in the list created here
     */
    Long load() {
        Long teacherId = teachers.register(new TeacherInput("Μαρία Παπαδοπούλου",
                TEACHER_EMAIL));
        Map<String, Long> regionIds = travel.regions().stream()
                .collect(Collectors.toMap(RegionOption::name, RegionOption::id));
        weeks.replaceWeek(teacherId, week(idOf(regionIds, KYPSELI)));
        lessons.replaceDurations(teacherId, new DurationsInput(List.of(
                new DurationInput(1, 60), new DurationInput(2, 90), new DurationInput(3, 120))));
        Map<String, Long> subjectIds = new HashMap<>();
        for (String subject : List.of(ANCIENT_GREEK, MODERN_GREEK, LATIN, HISTORY)) {
            subjectIds.put(subject, lessons.addSubject(teacherId, new SubjectInput(subject)));
        }
        travel.replaceTravelTimes(teacherId, new TravelTimesInput(TRIPS.stream()
                .map(trip -> trip.toInput(regionIds))
                .toList()));
        for (int i = 0; i < PUPILS.size(); i++) {
            // student1@example.com, student2@example.com...: unique and stable across runs.
            String email = "student" + (i + 1) + "@example.com";
            students.register(teacherId, PUPILS.get(i).toInput(email, subjectIds, regionIds));
        }
        return teacherId;
    }

    /** The school takes Monday 17-19, Wednesday 17-20 and Saturday 10-12, in Κυψέλη. */
    private static WeekInput week(Long schoolRegionId) {
        return new WeekInput(
                List.of(window(DayOfWeek.MONDAY, 15, 21), window(DayOfWeek.TUESDAY, 15, 21),
                        window(DayOfWeek.WEDNESDAY, 15, 21), window(DayOfWeek.THURSDAY, 15, 21),
                        window(DayOfWeek.FRIDAY, 15, 20), window(DayOfWeek.SATURDAY, 10, 14)),
                List.of(window(DayOfWeek.MONDAY, 17, 19), window(DayOfWeek.WEDNESDAY, 17, 20),
                        window(DayOfWeek.SATURDAY, 10, 12)),
                List.of(window(DayOfWeek.SUNDAY, 11, 13)), schoolRegionId);
    }

    /** A window on whole hours, e.g. {@code window(DayOfWeek.MONDAY, 15, 17)}. */
    private static WindowInput window(DayOfWeek day, int startHour, int endHour) {
        return new WindowInput(day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0));
    }

    /** Looks a name up, failing loudly instead of passing a null id to a service. */
    private static Long idOf(Map<String, Long> idsByName, String name) {
        Long id = idsByName.get(name);
        if (id == null) {
            throw new IllegalStateException("Unknown subject or region in dev data: " + name);
        }
        return id;
    }

    /** A travel time between two regions, by region name. */
    private record Trip(String region, String otherRegion, int minutes) {

        TravelTimeInput toInput(Map<String, Long> regionIds) {
            return new TravelTimeInput(idOf(regionIds, region),
                    idOf(regionIds, otherRegion), minutes);
        }
    }

    /** A subject a student takes, by subject name. */
    private record Takes(String subject, int lessonsPerWeek, GroupPreference group) {
    }

    /** A student, with subjects and region by name; ids are only known after loading. */
    private record Pupil(String fullName, Grade grade, String region, List<Takes> subjects,
            List<WindowInput> preferences, List<WindowInput> makeup) {

        StudentInput toInput(String email, Map<String, Long> subjectIds,
                Map<String, Long> regionIds) {
            List<EnrollmentInput> enrollments = subjects.stream()
                    .map(takes -> new EnrollmentInput(idOf(subjectIds, takes.subject()),
                            takes.lessonsPerWeek(), takes.group()))
                    .toList();
            return new StudentInput(fullName, email, grade, idOf(regionIds, region),
                    enrollments, preferences, makeup);
        }
    }
}
