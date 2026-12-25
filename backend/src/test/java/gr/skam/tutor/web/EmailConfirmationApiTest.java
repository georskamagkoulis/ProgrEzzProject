package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Duration;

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

import static gr.skam.tutor.web.TeacherApi.STUDENTS;
import static org.assertj.core.api.Assertions.assertThat;

/** The personal link that students get by email, and what using it says about the email. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class EmailConfirmationApiTest {

    private static final String ANNA = "anna@example.gr";
    private static final String ELENI = "eleni@example.gr";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final MovableClock clock;
    private final FormApi forms;

    private TeacherApi maria;
    private long subjectId;
    private String form;

    EmailConfirmationApiTest(MockMvcTester mvc, LoginSteps logins, MovableClock clock) {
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
        form = FormApi.open(maria);
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    /** Fills in the form, without confirming; returns the secret part of the link emailed. */
    private String answerForm(String student) {
        assertThat(forms.submit(form, student, true)).hasStatus(HttpStatus.NO_CONTENT);
        return logins.studentMail().linkTo(JsonPath.read(student, "$.email"));
    }

    private MvcTestResult confirmEmail(String link) {
        return mvc.post().uri("/api/answer/email-confirmation").header("X-Answer-Token", link)
                .exchange();
    }

    private long onlyStudentId() throws UnsupportedEncodingException {
        return JsonPath.<Integer>read(
                maria.get(STUDENTS).getResponse().getContentAsString(), "$[0].id");
    }

    private void assertConfirmed(boolean expected) {
        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$[0].emailConfirmed")
                .isEqualTo(expected);
    }

    private void assertAsksToConfirm(String link, boolean expected) {
        assertThat(forms.answer(link)).bodyJson().extractingPath("$.emailToConfirm")
                .isEqualTo(expected);
    }

    /** Otherwise anyone with the form could find out who has lessons with the teacher. */
    @Test
    void aTakenEmailGetsTheSameAnswerAsAFreeOneAndChangesNothing() throws Exception {
        long anna = maria.addStudent(ANNA, subjectId);

        MvcTestResult taken = forms.submit(form, maria.student(ANNA, subjectId)
                .replace("Άννα", "Κάποιος"), true);
        MvcTestResult free = forms.submit(form, maria.student(ELENI, subjectId), true);

        assertThat(taken).hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();
        assertThat(free).hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();
        assertThat(taken.getResponse().getHeaderNames())
                .containsExactlyInAnyOrderElementsOf(free.getResponse().getHeaderNames());
        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$").asArray().hasSize(2);
        assertThat(maria.get(STUDENTS + "/" + anna)).bodyJson().extractingPath("$.fullName")
                .isEqualTo("Άννα");
    }

    @Test
    void onlyTheButtonConfirmsTheEmailNotOpeningTheLink() throws Exception {
        String link = answerForm(maria.student(ANNA, subjectId));
        assertAsksToConfirm(link, true);
        assertThat(forms.answer(link)).bodyText().doesNotContain("Άννα", ANNA);
        assertConfirmed(false);

        assertThat(confirmEmail(link)).hasStatus(HttpStatus.NO_CONTENT);

        assertAsksToConfirm(link, false);
        assertThat(forms.answer(link)).bodyJson().extractingPath("$.student.email")
                .isEqualTo(ANNA);
        assertConfirmed(true);
        assertThat(confirmEmail("unknown")).hasStatus(HttpStatus.NOT_FOUND);
    }

    /** Not even which data would be accepted: the region could be guessed, one by one. */
    @Test
    void aStrangerWithTheLinkChangesNothingBeforeConfirming() throws Exception {
        String anna = maria.student(ANNA, subjectId);
        String link = answerForm(anna);

        assertThat(forms.change(link, anna.replace("Άννα", "Κάποιος"), true))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(forms.change(link, anna.replaceAll("\"regionId\": \\d+", "\"regionId\": 2"),
                true)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$[0].fullName")
                .isEqualTo("Άννα");

        assertThat(confirmEmail(link)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(forms.change(link, anna.replace("Άννα", "Άννα Μαρία")))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    /** The teacher may have sent it to anyone: it says nothing about the email. */
    @Test
    void aLinkFromTheTeacherOpensTheAnswerButConfirmsNothing() throws Exception {
        long anna = maria.addStudent(ANNA, subjectId);
        String link = FormApi.token(maria.post(linkPath(anna), ""), HttpStatus.OK);
        assertAsksToConfirm(link, false);

        assertThat(confirmEmail(link)).hasStatus(HttpStatus.NO_CONTENT);

        assertConfirmed(false);
    }

    private static String linkPath(long studentId) {
        return STUDENTS + "/" + studentId + "/answer-link";
    }

    /** This is also how a student who lost the link gets another, without the teacher. */
    @Test
    void whoeverAnswersAgainGetsANewLinkAndStaysConfirmed() throws Exception {
        String first = answerForm(maria.student(ANNA, subjectId));
        assertThat(logins.studentMail().textTo(ANNA)).contains("«Επιβεβαίωση»");
        confirmEmail(first);

        String second = answerForm(maria.student(ANNA, subjectId));

        assertThat(forms.answer(first)).hasStatus(HttpStatus.NOT_FOUND);
        assertAsksToConfirm(second, false);
        assertConfirmed(true);
        assertThat(logins.studentMail().textTo(ANNA)).contains("δεν κρατήθηκαν")
                .doesNotContain("«Επιβεβαίωση»");
    }

    @Test
    void theFormWritesToAStudentThreeTimesADay() throws Exception {
        answerForm(maria.student(ANNA, subjectId));
        answerForm(maria.student(ANNA, subjectId));
        String third = answerForm(maria.student(ANNA, subjectId));

        assertThat(answerForm(maria.student(ANNA, subjectId))).isEqualTo(third);
        assertThat(forms.answer(third)).hasStatus(HttpStatus.OK);

        clock.advance(Duration.ofHours(24));
        assertThat(answerForm(maria.student(ANNA, subjectId))).isNotEqualTo(third);
    }

    /** The page says the same, and the teacher sees who did not confirm. */
    @Test
    void theFormWritesToAPersonFiveTimesADayWhateverFollowsThePlus() throws Exception {
        for (int i = 1; i <= 5; i++) {
            answerForm(maria.student("anna+%d@example.gr".formatted(i), subjectId));
        }
        String sixth = "anna+6@example.gr";

        assertThat(forms.submit(form, maria.student(sixth, subjectId), true))
                .hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();

        assertThat(logins.studentMail().linksTo(sixth)).isZero();
        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$").asArray().hasSize(6);
    }

    @Test
    void theTeacherEmailsALinkThreeTimesADayAndTheLastOneStays() throws Exception {
        String path = linkPath(maria.addStudent(ANNA, subjectId)) + "/email";
        for (int i = 0; i < 3; i++) {
            assertThat(maria.post(path, "")).hasStatus(HttpStatus.ACCEPTED);
        }
        String third = logins.studentMail().linkTo(ANNA);

        assertThat(maria.post(path, "")).hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasHeader(HttpHeaders.RETRY_AFTER, "86401")
                .bodyText().contains(ErrorCode.TOO_MANY_REQUESTS.name());
        assertThat(forms.answer(third)).hasStatus(HttpStatus.OK);

        clock.advance(Duration.ofHours(24));
        assertThat(maria.post(path, "")).hasStatus(HttpStatus.ACCEPTED);
    }

    /** Or a stranger could send words of their own to any address. */
    @Test
    void theEmailHoldsTheTeachersNameAndNothingTypedInTheForm() throws Exception {
        answerForm(maria.student(ANNA, subjectId).replace("Άννα", "Κέρδισες δώρο"));

        assertThat(logins.studentMail().textTo(ANNA))
                .contains("Μαρία", "https://tests.example.gr/answer#")
                .doesNotContain("Κέρδισες");
    }

    @Test
    void anotherAddressIsNotConfirmedAndTheLinkSentToTheOldOneStops() throws Exception {
        String old = answerForm(maria.student(ANNA, subjectId));
        confirmEmail(old);
        long anna = onlyStudentId();

        assertThat(maria.put(STUDENTS + "/" + anna, maria.student(ELENI, subjectId)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertConfirmed(false);
        assertThat(forms.answer(old)).hasStatus(HttpStatus.NOT_FOUND);

        assertThat(maria.post(linkPath(anna) + "/email", "")).hasStatus(HttpStatus.ACCEPTED);
        assertThat(confirmEmail(logins.studentMail().linkTo(ELENI)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertConfirmed(true);
    }

    @Test
    void anotherTeacherCannotEmailTheStudent() throws Exception {
        String link = answerForm(maria.student(ANNA, subjectId));
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));

        assertThat(nikos.post(linkPath(onlyStudentId()) + "/email", ""))
                .hasStatus(HttpStatus.NOT_FOUND);

        assertThat(forms.answer(link)).hasStatus(HttpStatus.OK);
    }
}
