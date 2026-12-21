package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;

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

    private void prepareOneStudent() throws UnsupportedEncodingException {
        maria.saveWeek();
        assertThat(maria.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        maria.addStudent("anna@example.gr", maria.addSubject("Μαθηματικά"));
    }
}
