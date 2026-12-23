package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The assistant over HTTP, with one student who can come on Tuesday 16:00 to 20:00: the build
 * places one lesson of an hour. Whichever time the solver picks, another hour stays free on
 * one side of it, so forbidding it always leaves the student a time.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class AdjustmentApiTest {

    private static final String ADJUSTMENTS = "/api/adjustments";
    private static final String LOCKS = ADJUSTMENTS + "/locks";
    private static final String FORBIDDEN = ADJUSTMENTS + "/forbidden";
    private static final String BUILD = "/api/timetables/build";
    private static final String DRAFTS = "/api/timetables/drafts";
    private static final String FIRST_START = "$.best.lessons[0].start";

    private final MockMvcTester mvc;
    private final LoginSteps logins;

    private TeacherApi maria;

    AdjustmentApiTest(MockMvcTester mvc, LoginSteps logins) {
        this.mvc = mvc;
        this.logins = logins;
    }

    @BeforeEach
    void signInAndBuild() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        maria.saveWeek();
        assertThat(maria.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.post(TeacherApi.STUDENTS, maria.student("anna@example.gr",
                maria.addSubject("Μαθηματικά"), "16:00", "20:00")))
                .hasStatus(HttpStatus.CREATED);
        assertThat(maria.post(BUILD, "")).hasStatus(HttpStatus.ACCEPTED);
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    @Test
    void aLessonIsLockedOnceListedAndUnlocked() throws Exception {
        String lesson = lesson(builtLesson());

        int lock = id(maria.post(LOCKS, lesson));

        assertThat(id(maria.post(LOCKS, lesson))).isEqualTo(lock);
        assertThat(maria.get(ADJUSTMENTS)).hasStatusOk().bodyJson().satisfies(body -> {
            assertThat(body).extractingPath("$.locks").asArray().hasSize(1);
            assertThat(body).extractingPath("$.locks[0].id").isEqualTo(lock);
            assertThat(body).extractingPath("$.locks[0].students[0]").isEqualTo("Άννα");
            assertThat(body).extractingPath("$.forbidden").asArray().isEmpty();
        });
        assertThat(maria.delete(LOCKS + "/" + lock)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.delete(LOCKS + "/" + lock)).hasStatus(HttpStatus.NOT_FOUND);
        assertNothingIsAdjusted(maria);
    }

    @Test
    void aForbiddenTimeMovesTheLessonInTheNextTimetableUntilAllowedAgain() throws Exception {
        String start = read(maria.get(DRAFTS), FIRST_START);

        assertThat(maria.post(FORBIDDEN, lesson(builtLesson())))
                .hasStatus(HttpStatus.NO_CONTENT);

        // Nothing moves until the teacher builds again.
        assertThat(maria.get(DRAFTS)).bodyJson().extractingPath(FIRST_START).isEqualTo(start);
        maria.post(BUILD, "");
        assertThat(maria.get(DRAFTS)).bodyJson().extractingPath(FIRST_START)
                .isNotEqualTo(start);
        int forbidden = read(maria.get(ADJUSTMENTS), "$.forbidden[0].id");
        assertThat(maria.delete(FORBIDDEN + "/" + forbidden)).hasStatus(HttpStatus.NO_CONTENT);
        assertNothingIsAdjusted(maria);
    }

    /** What the app needs to say "in the next timetable" and to stop offering one more. */
    @Test
    void theBuildSaysWhetherTheAdjustmentsChangedSinceIt() throws Exception {
        assertAdjustmentsChanged(false);

        id(maria.post(LOCKS, lesson(builtLesson())));
        assertAdjustmentsChanged(true);

        maria.post(BUILD, "");
        assertAdjustmentsChanged(false);

        assertThat(maria.delete(ADJUSTMENTS)).hasStatus(HttpStatus.NO_CONTENT);
        assertAdjustmentsChanged(true);
        assertNothingIsAdjusted(maria);
    }

    @Test
    void oneMoreIsRefusedExactlyWhenTheBuildSaysTheAdjustmentsChanged() throws Exception {
        maria.post("/api/timetables/another", "");
        assertThat(maria.get(BUILD)).bodyJson().satisfies(body -> {
            assertThat(body).extractingPath("$.state").isEqualTo("DONE");
            assertThat(body).extractingPath("$.choices.adjustmentsChanged").isEqualTo(false);
        });

        id(maria.post(LOCKS, lesson(builtLesson())));
        maria.post("/api/timetables/another", "");

        assertThat(maria.get(BUILD)).bodyJson().satisfies(body -> {
            assertThat(body).extractingPath("$.failure").isEqualTo("CHANGED_MEANWHILE");
            assertThat(body).extractingPath("$.choices.adjustmentsChanged").isEqualTo(true);
        });
    }

    @Test
    void anotherTeacherFindsNoneOfIt() throws Exception {
        String lesson = lesson(builtLesson());
        int lock = id(maria.post(LOCKS, lesson));
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));

        assertThat(nikos.post(LOCKS, lesson)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.post(FORBIDDEN, lesson)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.delete(LOCKS + "/" + lock)).hasStatus(HttpStatus.NOT_FOUND);
        assertNothingIsAdjusted(nikos);
        assertThat(nikos.delete(ADJUSTMENTS)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(ADJUSTMENTS)).bodyJson().extractingPath("$.locks").asArray()
                .hasSize(1);

        // Forbidding the time of the locked lesson removes the lock.
        assertThat(maria.post(FORBIDDEN, lesson)).hasStatus(HttpStatus.NO_CONTENT);
        int forbidden = read(maria.get(ADJUSTMENTS), "$.forbidden[0].id");
        assertThat(nikos.delete(FORBIDDEN + "/" + forbidden)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(maria.get(ADJUSTMENTS)).bodyJson().satisfies(body -> {
            assertThat(body).extractingPath("$.locks").asArray().isEmpty();
            assertThat(body).extractingPath("$.forbidden").asArray().hasSize(1);
        });
    }

    @Test
    void aRequestWithoutALessonOrATokenIsRefused() {
        assertThat(maria.post(LOCKS, "{}")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.code").isEqualTo("INVALID_DATA");
        assertThat(maria.post(FORBIDDEN, "{}")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.code").isEqualTo("INVALID_DATA");
        assertThat(mvc.get().uri(ADJUSTMENTS)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private int builtLesson() throws UnsupportedEncodingException {
        return read(maria.get(DRAFTS), "$.best.lessons[0].id");
    }

    private static String lesson(int lessonId) {
        return "{\"lessonId\": %d}".formatted(lessonId);
    }

    private static int id(MvcTestResult created) throws UnsupportedEncodingException {
        assertThat(created).hasStatus(HttpStatus.CREATED);
        return read(created, "$.id");
    }

    private static <T> T read(MvcTestResult result, String path)
            throws UnsupportedEncodingException {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private void assertAdjustmentsChanged(boolean expected) {
        assertThat(maria.get(DRAFTS)).bodyJson().extractingPath("$.adjustmentsChanged")
                .isEqualTo(expected);
        assertThat(maria.get(BUILD)).bodyJson().extractingPath("$.choices.adjustmentsChanged")
                .isEqualTo(expected);
    }

    private static void assertNothingIsAdjusted(TeacherApi teacher) {
        assertThat(teacher.get(ADJUSTMENTS)).hasStatusOk().bodyJson().satisfies(body -> {
            assertThat(body).extractingPath("$.locks").asArray().isEmpty();
            assertThat(body).extractingPath("$.forbidden").asArray().isEmpty();
        });
    }
}
