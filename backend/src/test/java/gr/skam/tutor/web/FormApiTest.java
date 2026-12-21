package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static gr.skam.tutor.web.FormApi.FORM_LINK;
import static gr.skam.tutor.web.TeacherApi.STUDENTS;
import static org.assertj.core.api.Assertions.assertThat;

/** Students filling in the form and changing their answer over HTTP, on committed data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class FormApiTest {

    private static final String ANNA = "anna@example.gr";
    private static final String ELENI = "eleni@example.gr";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final JdbcClient jdbc;
    private final FormApi forms;
    private final MovableClock clock;

    private TeacherApi maria;
    private TeacherApi nikos;
    private long subjectId;

    FormApiTest(MockMvcTester mvc, LoginSteps logins, JdbcClient jdbc, MovableClock clock) {
        this.clock = clock;
        this.mvc = mvc;
        this.logins = logins;
        this.jdbc = jdbc;
        this.forms = new FormApi(mvc, logins);
    }

    @BeforeEach
    void signInTwoTeachers() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));
        maria.saveWeek();
        subjectId = maria.addSubject("Μαθηματικά");
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    private static void assertError(MvcTestResult result, HttpStatus status, ErrorCode code) {
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code.name());
        assertThat(result).bodyJson().doesNotHavePath("$.detail");
    }

    private static void assertNotFound(MvcTestResult result) {
        assertError(result, HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND);
    }

    private static void assertProblem(MvcTestResult result, String field, String code) {
        assertError(result, HttpStatus.BAD_REQUEST, ErrorCode.INVALID_DATA);
        assertThat(result).bodyJson().extractingPath("$.problems[?(@.field == '" + field
                + "')].code").asArray().containsExactly(code);
    }

    /** Not the one of {@link TeacherApi#student}. */
    private int anotherRegion() throws UnsupportedEncodingException {
        return JsonPath.read(maria.get("/api/regions").getResponse().getContentAsString(),
                "$[1].id");
    }

    private void assertStudents(int count) {
        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$").asArray().hasSize(count);
    }

    @Test
    void theFormShowsTheChoicesAndNothingAboutOtherStudents() throws Exception {
        nikos.addSubject("Φυσική");
        maria.addStudent(ELENI, subjectId);

        MvcTestResult form = forms.form(FormApi.open(maria));

        assertThat(form).hasStatus(HttpStatus.OK);
        assertThat(form).bodyJson().extractingPath("$.teacherName").isEqualTo("Μαρία");
        assertThat(form).bodyJson().extractingPath("$.hours[*].day").asArray()
                .containsExactly("TUESDAY");
        assertThat(form).bodyJson().extractingPath("$.makeupHours[*].day").asArray()
                .containsExactly("FRIDAY");
        assertThat(form).bodyJson().extractingPath("$.subjects[*].name").asArray()
                .containsExactly("Μαθηματικά");
        assertThat(form).bodyText().doesNotContain("Άννα", ELENI, LoginSteps.EMAIL);
    }

    @Test
    void theStudentIsInTheTeachersListAtOnce() throws Exception {
        String link = FormApi.open(maria);

        String personal = forms.join(link, maria.student(ANNA, subjectId));

        assertStudents(1);
        assertThat(forms.answer(personal)).bodyJson().extractingPath("$.student.email")
                .isEqualTo(ANNA);
        assertThat(forms.answer(personal)).bodyJson().extractingPath("$.form.teacherName")
                .isEqualTo("Μαρία");
        assertThat(jdbc.sql("select count(*) from student where email = :email"
                        + " and confirmed_at is not null and answer_token_hash <> :token")
                .param("email", ANNA).param("token", personal)
                .query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void withoutTheConfirmationNothingIsStoredAndEveryProblemIsListed() throws Exception {
        String link = FormApi.open(maria);

        MvcTestResult result = forms.submit(link, maria.student("", subjectId), false);

        assertProblem(result, "confirmed", "REQUIRED");
        assertThat(result).bodyJson().extractingPath("$.problems[*].field").asArray()
                .contains("confirmed", "email");
        assertStudents(0);
    }

    @Test
    void anAnswerWithoutAStudentIsRefused() throws Exception {
        String link = FormApi.open(maria);
        assertProblem(forms.submit(link, "null", true), "student", "REQUIRED");

        String personal = forms.join(link, maria.student(ANNA, subjectId));
        assertProblem(forms.change(personal, "null"), "student", "REQUIRED");
    }

    @Test
    void anotherTeachersSubjectCannotBeChosen() throws Exception {
        long others = nikos.addSubject("Φυσική");

        MvcTestResult result = forms.submit(FormApi.open(maria),
                maria.student(ANNA, others), true);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertStudents(0);
    }

    @Test
    void aFormNeverOpenedHasNoLink() {
        assertThat(maria.get(FORM_LINK)).bodyJson()
                .isStrictlyEqualTo("{\"token\": null, \"open\": false}");
        assertThat(maria.put(FORM_LINK, "{}")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aClosedFormLooksUnknownAndOpensAgainWithTheSameLink() throws Exception {
        String link = FormApi.open(maria);
        String personal = forms.join(link, maria.student(ANNA, subjectId));
        assertThat(maria.put(FORM_LINK, "{\"open\": false}")).hasStatus(HttpStatus.OK);

        assertNotFound(forms.form(link));
        assertNotFound(forms.submit(link, maria.student(ELENI, subjectId), true));
        assertNotFound(forms.form("unknown"));
        assertThat(forms.answer(personal)).hasStatus(HttpStatus.OK);

        assertThat(FormApi.open(maria)).isEqualTo(link);
        assertThat(forms.form(link)).hasStatus(HttpStatus.OK);
    }

    @Test
    void aNewLinkStopsTheOldOneButNotTheStudentsOwn() throws Exception {
        String old = FormApi.open(maria);
        String personal = forms.join(old, maria.student(ANNA, subjectId));

        String renewed = FormApi.token(maria.post(FORM_LINK + "/renewal", ""), HttpStatus.OK);

        assertNotFound(forms.form(old));
        assertThat(forms.form(renewed)).hasStatus(HttpStatus.OK);
        assertThat(forms.answer(personal)).hasStatus(HttpStatus.OK);
    }

    @Test
    void twoTapsAddOneStudent() throws Exception {
        String link = FormApi.open(maria);
        String student = maria.student(ANNA, subjectId);
        List<Callable<Integer>> taps = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            taps.add(() -> forms.submit(link, student, true).getResponse().getStatus());
        }

        assertThat(AtOnce.run(taps)).containsExactlyInAnyOrder(201, 400);
        assertStudents(1);
    }

    @Test
    void theFormTakesNoMoreThanAHundredStudents() throws Exception {
        String link = FormApi.open(maria);
        forms.join(link, maria.student(ANNA, subjectId));
        for (int i = 1; i < 100; i++) {
            jdbc.sql("""
                    insert into student (teacher_id, full_name, email, grade, region_id,
                        created_at)
                    select teacher_id, full_name, :email, grade, region_id, created_at
                    from student where email = :first
                    """).param("email", i + ELENI).param("first", ANNA).update();
        }

        assertError(forms.submit(link, maria.student(ELENI, subjectId), true),
                HttpStatus.CONFLICT, ErrorCode.FORM_FULL);
    }

    /** The same subject and the same hours, kept in another order: no unique key in the way. */
    @Test
    void aChangedAnswerReplacesTheOldOne() throws Exception {
        String personal = forms.join(FormApi.open(maria), maria.student(ANNA, subjectId));
        String changed = maria.student(ANNA, subjectId).replace("Άννα", "Άννα Μαρία")
                .replace("\"preferences\": [", "\"preferences\": "
                        + "[{\"day\": \"TUESDAY\", \"start\": \"19:00\", \"end\": \"20:00\"}, ");

        assertThat(forms.change(personal, changed)).hasStatus(HttpStatus.NO_CONTENT);

        MvcTestResult answer = forms.answer(personal);
        assertThat(answer).bodyJson().extractingPath("$.student.fullName")
                .isEqualTo("Άννα Μαρία");
        assertThat(answer).bodyJson().extractingPath("$.student.preferences[*].start").asArray()
                .containsExactly("19:00:00", "17:00:00");
        assertThat(answer).bodyJson().extractingPath("$.student.enrollments").asArray()
                .hasSize(1);
        assertStudents(1);
    }

    /** Otherwise an answer refused anyway would tell, leaving no trace, who has lessons. */
    @Test
    void aTakenEmailIsSaidOnlyWhenNothingElseIsWrong() throws Exception {
        String link = FormApi.open(maria);
        maria.addStudent(ANNA, subjectId);

        MvcTestResult unconfirmed = forms.submit(link, maria.student(ANNA, subjectId), false);
        assertProblem(unconfirmed, "confirmed", "REQUIRED");
        assertThat(unconfirmed).bodyJson().extractingPath("$.problems").asArray().hasSize(1);
        assertProblem(forms.submit(link, maria.student(ANNA, subjectId), true), "email",
                "DUPLICATE");
    }

    /**
     * Each try tells whoever asks something; after ten, every new student and new email gets
     * the same answer, taken or not. Answers without a new email still go through.
     */
    @Test
    void afterTenTriesOfEmailsTheFormPausesForEveryEmail() throws Exception {
        String link = FormApi.open(maria);
        maria.addStudent(ANNA, subjectId);
        String eleni = forms.join(link, maria.student(ELENI, subjectId));
        useTheTriesOfADay(link, eleni);

        assertPaused(forms.submit(link, maria.student(ANNA, subjectId), true));
        assertPaused(forms.submit(link, maria.student("free@example.gr", subjectId), true));
        assertPaused(forms.change(eleni, maria.student("other@example.gr", subjectId)));
        assertThat(forms.change(eleni, maria.student("new@example.gr", subjectId)))
                .hasStatus(HttpStatus.NO_CONTENT);

        clock.advance(Duration.ofHours(24));
        assertProblem(forms.submit(link, maria.student(ANNA, subjectId), true), "email",
                "DUPLICATE");
    }

    /** Whoever paused the form with its link has no new link to pause it again. */
    @Test
    void aNewLinkGivesTheFormItsTriesAgain() throws Exception {
        String link = FormApi.open(maria);
        maria.addStudent(ANNA, subjectId);
        String eleni = forms.join(link, maria.student(ELENI, subjectId));
        useTheTriesOfADay(link, eleni);

        String renewed = FormApi.token(maria.post(FORM_LINK + "/renewal", ""), HttpStatus.OK);

        assertProblem(forms.submit(renewed, maria.student(ANNA, subjectId), true), "email",
                "DUPLICATE");
    }

    /** A new link does not give a personal link back its new emails of the day. */
    @Test
    void aPersonalLinkTriesThreeNewEmailsADayWhateverTheLinkOfTheForm() throws Exception {
        String eleni = forms.join(FormApi.open(maria), maria.student(ELENI, subjectId));
        for (int i = 1; i <= 3; i++) {
            assertThat(forms.change(eleni, maria.student("new" + i + "@example.gr", subjectId)))
                    .hasStatus(HttpStatus.NO_CONTENT);
        }

        FormApi.token(maria.post(FORM_LINK + "/renewal", ""), HttpStatus.OK);

        assertPaused(forms.change(eleni, maria.student("new4@example.gr", subjectId)));
        assertThat(forms.change(eleni, maria.student("new3@example.gr", subjectId)))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    /** Nine emails found taken, and a new email of a personal link that goes through. */
    private void useTheTriesOfADay(String link, String personal)
            throws UnsupportedEncodingException {
        String anna = maria.student(ANNA, subjectId);
        for (int i = 0; i < 9; i++) {
            assertProblem(forms.submit(link, anna, true), "email", "DUPLICATE");
        }
        assertThat(forms.change(personal, maria.student("new@example.gr", subjectId)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertPaused(forms.change(personal, maria.student(ELENI, subjectId)));
    }

    private static void assertPaused(MvcTestResult result) {
        assertError(result, HttpStatus.CONFLICT, ErrorCode.FORM_PAUSED);
    }

    @Test
    void aRefusedChangeKeepsTheOldAnswer() throws Exception {
        String personal = forms.join(FormApi.open(maria), maria.student(ANNA, subjectId));
        maria.addStudent(ELENI, subjectId);
        String before = forms.answer(personal).getResponse().getContentAsString();

        assertProblem(forms.change(personal, maria.student(ELENI, subjectId)), "email",
                "DUPLICATE");
        assertProblem(forms.change(personal, maria.student(ANNA, subjectId)
                .replaceAll("\"regionId\": \\d+", "\"regionId\": " + anotherRegion())),
                "regionId", "CANNOT_CHANGE");

        assertThat(forms.answer(personal)).bodyText().isEqualTo(before);
    }

    @Test
    void theTeacherGivesANewLinkToAStudentWhoLostTheirs() throws Exception {
        String lost = forms.join(FormApi.open(maria), maria.student(ANNA, subjectId));
        long studentId = studentId(ANNA);
        String path = STUDENTS + "/" + studentId + "/answer-link";
        assertNotFound(nikos.post(path, ""));
        assertThat(forms.answer(lost)).hasStatus(HttpStatus.OK);

        String renewed = FormApi.token(maria.post(path, ""), HttpStatus.OK);

        assertNotFound(forms.answer(lost));
        assertNotFound(forms.change(lost, maria.student(ANNA, subjectId)));
        assertThat(forms.answer(renewed)).hasStatus(HttpStatus.OK);
    }

    /** Without the lock, whichever is saved last would write the other's old values back. */
    @Test
    void aNewLinkAndAChangeAtOnceBothLast() throws Exception {
        String personal = forms.join(FormApi.open(maria), maria.student(ANNA, subjectId));
        String path = STUDENTS + "/" + studentId(ANNA) + "/answer-link";
        String changed = maria.student(ANNA, subjectId).replace("Άννα", "Άννα Μαρία");

        List<Integer> results = AtOnce.run(List.of(
                () -> maria.post(path, "").getResponse().getStatus(),
                () -> forms.change(personal, changed).getResponse().getStatus()));

        // The change comes first and is kept, or finds its link replaced.
        assertThat(results.getFirst()).isEqualTo(200);
        Map<Integer, String> nameByResult = Map.of(204, "Άννα Μαρία", 404, "Άννα");
        assertThat(nameByResult).containsKey(results.getLast());
        assertNotFound(forms.answer(personal));
        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$[0].fullName")
                .isEqualTo(nameByResult.get(results.getLast()));
    }

    @Test
    void aStudentTheTeacherAddedConfirmsOnTheFirstChange() throws Exception {
        long added = maria.addStudent(ANNA, subjectId);
        String student = maria.student(ANNA, subjectId);
        String link = FormApi.token(
                maria.post(STUDENTS + "/" + added + "/answer-link", ""), HttpStatus.OK);
        assertConfirmed(link, false);

        assertProblem(forms.change(link, student), "confirmed", "REQUIRED");
        assertConfirmed(link, false);

        assertThat(forms.change(link, student, true)).hasStatus(HttpStatus.NO_CONTENT);
        assertConfirmed(link, true);
        assertThat(forms.change(link, student)).hasStatus(HttpStatus.NO_CONTENT);
    }

    private void assertConfirmed(String link, boolean expected) {
        assertThat(forms.answer(link)).bodyJson().extractingPath("$.confirmed")
                .isEqualTo(expected);
    }

    @Test
    void theSameAnswerIsCheckedAgainstTheTeachersNewHours() throws Exception {
        String student = maria.student(ANNA, subjectId);
        String personal = forms.join(FormApi.open(maria), student);
        assertThat(maria.put("/api/week", "{\"work\": [], \"blocked\": [], \"makeup\": []}"))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertError(forms.change(personal, student), HttpStatus.BAD_REQUEST,
                ErrorCode.INVALID_DATA);
    }

    private long studentId(String email) {
        return jdbc.sql("select id from student where email = :email")
                .param("email", email).query(Long.class).single();
    }

    @Test
    void aDeletedStudentsLinkOpensNothing() throws Exception {
        String personal = forms.join(FormApi.open(maria), maria.student(ANNA, subjectId));
        long studentId = studentId(ANNA);

        assertThat(maria.delete(STUDENTS + "/" + studentId)).hasStatus(HttpStatus.NO_CONTENT);

        assertNotFound(forms.answer(personal));
    }

    /** What opens the form must not open anything of the teacher. */
    @ParameterizedTest
    @ValueSource(strings = {FORM_LINK, STUDENTS, "/api/form", "/api/form/a/b"})
    void everythingElseStaysClosed(String path) {
        assertThat(mvc.get().uri(path)).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
