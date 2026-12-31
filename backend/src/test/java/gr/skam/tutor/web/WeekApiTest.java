package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cancellations over HTTP. Άννα has one lesson, on Tuesday, and can make it up on Friday
 * 10:00 to 11:00. Weeks are counted from the server's current one: the clock is shared with
 * other tests, which move it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class WeekApiTest {

    private static final String WEEKS = "/api/weeks";
    private static final String CURRENT = WEEKS + "/current";
    private static final String PROPOSALS = WEEKS + "/proposals";
    private static final String CHANGES = WEEKS + "/changes";
    private static final String EXCEL = "/excel";
    private static final String READINESS = "/readiness";
    private static final String TIMETABLE_IN_USE = "/api/timetables/active";
    private static final String CODE = "$.code";
    private static final String MAKE_UPS = "$.makeUps";

    private final MockMvcTester mvc;
    private final LoginSteps logins;

    private TeacherApi maria;
    private long subject;
    private long anna;

    WeekApiTest(MockMvcTester mvc, LoginSteps logins) {
        this.mvc = mvc;
        this.logins = logins;
    }

    @BeforeEach
    void signInAndUseATimetable() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        subject = prepare(maria);
        anna = maria.addStudent("anna@example.gr", subject);
        useANewTimetable(maria);
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    @Test
    void aCancellationIsProposedConfirmedOnceAndUndone() throws Exception {
        LocalDate week = nextWeek();
        String cancellation = cancellation(week, lesson(maria), true);

        MvcTestResult proposal = maria.post(PROPOSALS, cancellation);

        assertThat(proposal).hasStatusOk().bodyJson().satisfies(body -> {
            assertThat(body).extractingPath("$.makeUps[0].day").isEqualTo("FRIDAY");
            assertThat(body).extractingPath("$.makeUps[0].start").isEqualTo("10:00:00");
        });
        // Nothing is saved until the teacher confirms.
        assertThat(maria.get(path(week))).hasStatusOk().bodyJson().satisfies(body -> {
            assertThat(body).extractingPath(MAKE_UPS).asArray().isEmpty();
            assertThat(body).extractingPath("$.cancellationsLeft").isEqualTo(2);
            assertThat(body).extractingPath("$.canUndo").isEqualTo(false);
        });

        String confirmation = confirmation(week, lesson(maria), proposal);
        assertThat(maria.post(CHANGES, confirmation)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.post(CHANGES, confirmation)).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath(CODE).isEqualTo("CHANGED_MEANWHILE");
        assertThat(maria.get(path(week))).bodyJson().satisfies(body -> {
            assertThat(body).extractingPath(MAKE_UPS).asArray().hasSize(1);
            assertThat(body).extractingPath("$.cancellationsLeft").isEqualTo(1);
            assertThat(body).extractingPath("$.canUndo").isEqualTo(true);
        });

        assertThat(maria.delete(path(week) + "/changes")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(path(week))).bodyJson().extractingPath(MAKE_UPS).asArray()
                .isEmpty();
    }

    @Test
    void theCurrentWeekStartsOnAMondayAndLessonsOfAPastOneHaveBegun() throws Exception {
        LocalDate current = currentWeek();
        assertThat(current.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
        LocalDate past = current.minusWeeks(1);

        assertThat(maria.get(path(past))).bodyJson().extractingPath("$.begunLessonIds")
                .asArray().containsExactly(lesson(maria));
        assertThat(maria.get(path(nextWeek()))).bodyJson().extractingPath("$.begunLessonIds")
                .asArray().isEmpty();
        assertThat(maria.post(PROPOSALS, cancellation(past, lesson(maria), true)))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().satisfies(body -> {
                    assertThat(body).extractingPath("$.problems[0].field")
                            .isEqualTo("cancellations[0]");
                    assertThat(body).extractingPath("$.problems[0].code")
                            .isEqualTo("ALREADY_BEGUN");
                });
    }

    @Test
    void anotherTeacherNeitherSeesNorCancelsTheLessons() throws Exception {
        LocalDate week = nextWeek();
        String cancellation = cancellation(week, lesson(maria), false);
        MvcTestResult proposal = maria.post(PROPOSALS, cancellation);
        String confirmation = confirmation(week, lesson(maria), proposal);
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));

        // Without a timetable in use there is no week at all.
        assertThat(nikos.get(CURRENT)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.get(WEEKS + READINESS)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.post(PROPOSALS, cancellation)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.delete(path(week) + "/changes")).hasStatus(HttpStatus.NOT_FOUND);

        // With one, another teacher's lesson is still unknown, and that week is untouched.
        nikos.addStudent("zoe@example.gr", prepare(nikos));
        useANewTimetable(nikos);
        assertThat(nikos.post(PROPOSALS, cancellation)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.post(CHANGES, confirmation)).hasStatus(HttpStatus.CONFLICT);
        assertThat(maria.get(path(week))).bodyJson().extractingPath("$.lessons").asArray()
                .hasSize(1);
    }

    @Test
    void theTimetableAndAWeekAreExcelFilesOfTheirTeacherOnly() throws Exception {
        String everyWeek = TIMETABLE_IN_USE + EXCEL;
        String week = path(nextWeek()) + EXCEL;
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));

        for (String file : List.of(everyWeek, week)) {
            assertThat(maria.get(file)).hasStatusOk()
                    .hasContentType("application/vnd.openxmlformats-officedocument"
                            + ".spreadsheetml.sheet")
                    .headers().hasHeaderSatisfying(HttpHeaders.CONTENT_DISPOSITION, values ->
                            assertThat(values.getFirst()).startsWith("attachment"));
            assertThat(nikos.get(file)).hasStatus(HttpStatus.NOT_FOUND)
                    .bodyJson().extractingPath(CODE).isEqualTo("NOT_FOUND");
            assertThat(mvc.get().uri(file)).hasStatus(HttpStatus.UNAUTHORIZED);
        }
        assertThat(maria.get(path(nextWeek().plusDays(1)) + EXCEL))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    /** The lesson stays at the old home until the next timetable, so both regions count. */
    @Test
    void afterAStudentMovesTheMissingTripIsNamed() throws Exception {
        assertThat(maria.get(WEEKS + READINESS)).hasStatusOk().bodyJson()
                .extractingPath("$.missingTravelTimes").asArray().isEmpty();
        String regions = body(maria.get("/api/regions"));
        int first = JsonPath.read(regions, "$[0].id");
        int second = JsonPath.read(regions, "$[1].id");
        String moved = maria.student("anna@example.gr", subject)
                .replace("\"regionId\": " + first, "\"regionId\": " + second);
        assertThat(maria.put(TeacherApi.STUDENTS + "/" + anna, moved))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(maria.post(PROPOSALS, cancellation(nextWeek(), lesson(maria), true)))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath(CODE).isEqualTo("NOT_READY");

        assertThat(maria.get(WEEKS + READINESS)).bodyJson()
                .extractingPath("$.missingTravelTimes").asArray().hasSize(1);
        // A new timetable needs no trip: everyone lives in one region again.
        assertThat(maria.get("/api" + READINESS)).bodyJson()
                .extractingPath("$.missingTravelTimes").asArray().isEmpty();
    }

    @Test
    void aTimetableThatTheSchoolNowOverlapsHasNoWeek() throws Exception {
        maria.addStudent("nikos@example.gr", subject);
        useANewTimetable(maria);
        int region = JsonPath.read(body(maria.get("/api/regions")), "$[0].id");
        assertThat(maria.put(TeacherApi.WEEK, """
                {"work": [{"day": "TUESDAY", "start": "16:00", "end": "20:00"},
                          {"day": "WEDNESDAY", "start": "16:00", "end": "20:00"}],
                 "blocked": [{"day": "TUESDAY", "start": "16:00", "end": "20:00"}],
                 "makeup": [{"day": "FRIDAY", "start": "10:00", "end": "12:00"}],
                 "schoolRegionId": %d}
                """.formatted(region))).hasStatus(HttpStatus.NO_CONTENT);

        // One lesson is cancelled; the other cannot stay where it is, nor go anywhere else.
        assertThat(maria.post(PROPOSALS, cancellation(nextWeek(), lesson(maria), true)))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath(CODE).isEqualTo("NO_WEEK_FOUND");
    }

    @Test
    void aWrongRequestIsRefused() throws Exception {
        LocalDate week = nextWeek();

        assertThat(maria.get(path(week.plusDays(1)))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(maria.get(WEEKS + "/tomorrow")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(maria.post(PROPOSALS, "{}")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath(CODE).isEqualTo("INVALID_DATA");
        // A "yes" that does not say to what.
        assertThat(maria.post(CHANGES, cancellation(week, lesson(maria), true)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath(CODE).isEqualTo("INVALID_DATA");
        assertThat(mvc.get().uri(CURRENT)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** Ready data but for a student; returns the subject. */
    private static long prepare(TeacherApi teacher) throws UnsupportedEncodingException {
        teacher.saveWeek();
        assertThat(teacher.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        return teacher.addSubject("Μαθηματικά");
    }

    private static void useANewTimetable(TeacherApi teacher)
            throws UnsupportedEncodingException {
        assertThat(teacher.post("/api/timetables/build", "")).hasStatus(HttpStatus.ACCEPTED);
        int best = JsonPath.read(body(teacher.get("/api/timetables/drafts")), "$.best.id");
        assertThat(teacher.put(TIMETABLE_IN_USE, """
                {"timetableId": %d, "rebuildAccepted": false}
                """.formatted(best))).hasStatus(HttpStatus.NO_CONTENT);
    }

    private static int lesson(TeacherApi teacher) throws UnsupportedEncodingException {
        return JsonPath.read(body(teacher.get(TIMETABLE_IN_USE)), "$.lessons[0].id");
    }

    private LocalDate currentWeek() throws UnsupportedEncodingException {
        return LocalDate.parse(JsonPath.read(body(maria.get(CURRENT)), "$.weekStart"));
    }

    private LocalDate nextWeek() throws UnsupportedEncodingException {
        return currentWeek().plusWeeks(1);
    }

    private static String path(LocalDate weekStart) {
        return WEEKS + "/" + weekStart;
    }

    private static String cancellation(LocalDate week, int lessonId, boolean makeUp) {
        return "{%s}".formatted(cancelled(week, lessonId, makeUp));
    }

    private static String cancelled(LocalDate week, int lessonId, boolean makeUp) {
        return """
                "weekStart": "%s", "cancellations": [{"lessonId": %d, "makeUp": %b}]
                """.formatted(week, lessonId, makeUp);
    }

    /** As the app sends it: the times of the proposal, by lesson. */
    private static String confirmation(LocalDate week, int lessonId, MvcTestResult proposal)
            throws UnsupportedEncodingException {
        String before = lessonTime(proposal, "$.before[0]", "lessonId");
        boolean makeUp = !JsonPath.<List<?>>read(body(proposal), MAKE_UPS).isEmpty();
        String after = makeUp ? lessonTime(proposal, "$.lessons[0]", "id") : "";
        return """
                {%s, "seen": {"before": [%s], "after": [%s]}}
                """.formatted(cancelled(week, lessonId, makeUp), before, after);
    }

    private static String lessonTime(MvcTestResult proposal, String path, String id)
            throws UnsupportedEncodingException {
        String json = body(proposal);
        return """
                {"lessonId": %d, "day": "%s", "start": "%s", "end": "%s"}
                """.formatted(JsonPath.<Integer>read(json, path + "." + id),
                JsonPath.<String>read(json, path + ".day"),
                JsonPath.<String>read(json, path + ".start"),
                JsonPath.<String>read(json, path + ".end"));
    }

    private static String body(MvcTestResult result) throws UnsupportedEncodingException {
        return result.getResponse().getContentAsString();
    }
}
