package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;

import com.jayway.jsonpath.JsonPath;
import gr.skam.tutor.service.SameThreadBuilds;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The button in two steps over HTTP. Builds run on the request's thread here
 * ({@link SameThreadBuilds}), so the press answers with the finished build; on the server it
 * answers while the build waits or runs.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class TimetableApiTest {

    private static final String BUILD = "/api/timetables/build";
    private static final String ANOTHER = "/api/timetables/another";
    private static final String DRAFTS = "/api/timetables/drafts";
    private static final String ACTIVE = "/api/timetables/active";

    private final MockMvcTester mvc;
    private final LoginSteps logins;

    private TeacherApi maria;

    TimetableApiTest(MockMvcTester mvc, LoginSteps logins) {
        this.mvc = mvc;
        this.logins = logins;
    }

    @BeforeEach
    void signIn() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    @Test
    void missingDataIsRefusedAtOnceAndNothingStarts() {
        assertThat(maria.post(BUILD, "")).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.code").isEqualTo("NOT_READY");
        assertThat(maria.post(ANOTHER, "")).hasStatus(HttpStatus.CONFLICT);

        assertThat(maria.get(BUILD)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void theBuildIsReadByTheTeacherWhoStartedItOnly() throws Exception {
        prepareOneStudent();

        assertThat(maria.post(BUILD, "")).hasStatus(HttpStatus.ACCEPTED)
                .bodyJson().extractingPath("$.kind").isEqualTo("BUILD");

        assertThat(maria.get(BUILD)).hasStatusOk().bodyJson()
                .satisfies(body -> {
                    assertThat(body).extractingPath("$.state").isEqualTo("DONE");
                    assertThat(body).extractingPath("$.failure").isNull();
                    // Two lessons a week go on different days: one fits on the one Tuesday.
                    assertThat(body).extractingPath("$.choices.best.lessons").asArray()
                            .hasSize(1);
                });
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));
        assertThat(nikos.get(BUILD)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void oneMoreComesTheSameWay() throws Exception {
        prepareOneStudent();
        assertThat(maria.post(ANOTHER, "")).hasStatus(HttpStatus.ACCEPTED);
        assertThat(maria.get(BUILD)).bodyJson()
                .satisfies(body -> {
                    assertThat(body).extractingPath("$.kind").isEqualTo("ANOTHER");
                    assertThat(body).extractingPath("$.failure").isEqualTo("NO_BUILD");
                });

        maria.post(BUILD, "");
        assertThat(maria.post(ANOTHER, "")).hasStatus(HttpStatus.ACCEPTED);

        // An alternative moves at least three lessons: with one, there is none.
        assertThat(maria.get(BUILD)).bodyJson()
                .satisfies(body -> {
                    assertThat(body).extractingPath("$.state").isEqualTo("DONE");
                    assertThat(body).extractingPath("$.noMoreAlternatives").isEqualTo(true);
                });
    }

    @Test
    void theTeacherChoosesATimetableAndIsAskedFirstIfItNeedsRebuilding() throws Exception {
        long anna = prepareOneStudent();
        assertThat(maria.get(DRAFTS)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(maria.get(ACTIVE)).hasStatus(HttpStatus.NOT_FOUND);
        maria.post(BUILD, "");
        Integer best = JsonPath.read(maria.get(DRAFTS).getResponse().getContentAsString(),
                "$.best.id");

        // GDPR erasure takes the student's lessons out: the timetable needs rebuilding.
        assertThat(maria.delete("/api/students/" + anna)).hasStatus(HttpStatus.NO_CONTENT);
        // A new student since the build: a gentle sign, not a reason to ask.
        long nikos = maria.addStudent("nikos@example.gr", maria.addSubject("Φυσική"));
        assertThat(maria.get(DRAFTS)).bodyJson().satisfies(body -> {
            assertThat(body).extractingPath("$.best.changes[0].reason")
                    .isEqualTo("STUDENTS_CHANGED");
            assertThat(body).extractingPath("$.best.changes[0].studentIds[0]")
                    .isEqualTo((int) nikos);
        });
        // The app sees it before it asks, and asks the teacher first.
        assertThat(maria.get(DRAFTS)).bodyJson().extractingPath("$.best.needsRebuild")
                .isEqualTo(true);
        assertThat(maria.put(ACTIVE, choice(best, false))).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.code").isEqualTo("NEEDS_REBUILD");
        assertThat(maria.get(ACTIVE)).hasStatus(HttpStatus.NOT_FOUND);

        assertThat(maria.put(ACTIVE, choice(best, true))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(ACTIVE)).hasStatusOk().bodyJson()
                .satisfies(body -> {
                    assertThat(body).extractingPath("$.id").isEqualTo(best);
                    assertThat(body).extractingPath("$.needsRebuild").isEqualTo(true);
                });
    }

    @Test
    void aChoiceWithoutATimetableOrOfAnotherTeachersIsRefused() throws Exception {
        prepareOneStudent();
        maria.post(BUILD, "");
        Integer best = JsonPath.read(maria.get(DRAFTS).getResponse().getContentAsString(),
                "$.best.id");

        // A choice with no timetable: readable, but not valid.
        assertThat(maria.put(ACTIVE, "{\"rebuildAccepted\": true}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.code").isEqualTo("INVALID_DATA");
        // No answer to the question at all: the body cannot be read.
        assertThat(maria.put(ACTIVE, "{\"timetableId\": " + best + "}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));
        assertThat(nikos.put(ACTIVE, choice(best, true))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.get(DRAFTS)).hasStatus(HttpStatus.NOT_FOUND);
    }

    private static String choice(int timetableId, boolean rebuildAccepted) {
        return """
                {"timetableId": %d, "rebuildAccepted": %b}
                """.formatted(timetableId, rebuildAccepted);
    }

    private long prepareOneStudent() throws UnsupportedEncodingException {
        maria.saveWeek();
        assertThat(maria.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        return maria.addStudent("anna@example.gr", maria.addSubject("Μαθηματικά"));
    }
}
