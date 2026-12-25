package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.util.List;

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

/** A form takes 40 answers an hour, whoever sends them and from wherever. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class FormBusyApiTest {

    private static final String ANNA = "anna@example.gr";
    private static final String ELENI = "eleni@example.gr";
    private static final int MAX = 40;

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final MovableClock clock;
    private final FormApi forms;

    private TeacherApi maria;
    private long subjectId;
    private String link;

    FormBusyApiTest(MockMvcTester mvc, LoginSteps logins, MovableClock clock) {
        this.mvc = mvc;
        this.logins = logins;
        this.clock = clock;
        this.forms = new FormApi(mvc, logins);
    }

    @BeforeEach
    void openAForm() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        maria.saveWeek();
        subjectId = maria.addSubject("Μαθηματικά");
        link = FormApi.open(maria);
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    private MvcTestResult submit(String email) throws UnsupportedEncodingException {
        return forms.submit(link, maria.student(email, subjectId), true);
    }

    /** The same student each time: also an answer that adds nobody counts. */
    private void sendAnswers(int count) throws UnsupportedEncodingException {
        for (int i = 0; i < count; i++) {
            assertThat(submit(ANNA)).hasStatus(HttpStatus.NO_CONTENT);
        }
    }

    @Test
    void afterFortyAnswersKnownAndNewEmailsWaitAlikeUntilTheHourEnds() throws Exception {
        sendAnswers(MAX);
        clock.advance(Duration.ofMinutes(20));

        for (String email : List.of(ANNA, ELENI)) {
            MvcTestResult refused = submit(email);
            assertThat(refused).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
            assertThat(refused).hasHeader(HttpHeaders.RETRY_AFTER, "2401");
            assertThat(refused).bodyJson().extractingPath("$.code").isEqualTo("FORM_BUSY");
        }
        assertThat(maria.get(TeacherApi.STUDENTS)).bodyJson().extractingPath("$").asArray()
                .hasSize(1);
        // Reading the form is not an answer: the page still opens.
        assertThat(forms.form(link)).hasStatus(HttpStatus.OK);

        clock.advance(Duration.ofMinutes(40));
        assertThat(submit(ELENI)).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void anAnswerWithProblemsDoesNotCount() throws Exception {
        sendAnswers(MAX - 1);

        assertThat(submit("")).hasStatus(HttpStatus.BAD_REQUEST);

        sendAnswers(1);
        assertThat(submit(ANNA)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    /** What a teacher does when the link fell into the wrong hands. */
    @Test
    void aNewLinkStartsFromZero() throws Exception {
        sendAnswers(MAX);

        link = FormApi.token(maria.post(FormApi.FORM_LINK + "/renewal", ""), HttpStatus.OK);

        assertThat(submit(ELENI)).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void anotherTeachersFormIsNotBusy() throws Exception {
        sendAnswers(MAX);
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));
        nikos.saveWeek();
        long physics = nikos.addSubject("Φυσική");

        assertThat(forms.submit(FormApi.open(nikos), nikos.student(ANNA, physics), true))
                .hasStatus(HttpStatus.NO_CONTENT);
    }
}
