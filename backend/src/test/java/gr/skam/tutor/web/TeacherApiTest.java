package gr.skam.tutor.web;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static gr.skam.tutor.web.TeacherApi.STUDENTS;
import static gr.skam.tutor.web.TeacherApi.SUBJECTS;
import static gr.skam.tutor.web.TeacherApi.WEEK;
import static org.assertj.core.api.Assertions.assertThat;

/** What teachers set up over HTTP, that each sees only their own, and how errors look. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class TeacherApiTest {

    private static final String ANNA = "anna@example.gr";

    private final MockMvcTester mvc;
    private final LoginSteps logins;

    private TeacherApi maria;
    private TeacherApi nikos;

    TeacherApiTest(MockMvcTester mvc, LoginSteps logins) {
        this.mvc = mvc;
        this.logins = logins;
    }

    @BeforeEach
    void signInTwoTeachers() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));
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

    private static void assertProblem(MvcTestResult result, String field, String code) {
        assertError(result, HttpStatus.BAD_REQUEST, ErrorCode.INVALID_DATA);
        assertThat(result).bodyJson().extractingPath("$.problems").asArray().hasSize(1);
        assertThat(result).bodyJson().extractingPath("$.problems[0].field").isEqualTo(field);
        assertThat(result).bodyJson().extractingPath("$.problems[0].code").isEqualTo(code);
    }

    private static void assertEmptyList(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$").asArray().isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "/api/week | {'work': [{'day': 'MONDAY', 'start': '16:00:00', 'end': '20:00:00'}],"
                    + " 'blocked': [], 'makeup': [], 'schoolRegionId': null}",
            "/api/durations | {'durations': [{'groupSize': 1, 'minutes': 60},"
                    + " {'groupSize': 2, 'minutes': 90}]}",
            "/api/travel-times | {'travelTimes': [{'regionId': 1, 'otherRegionId': 2,"
                    + " 'minutes': 25}]}"}, quoteCharacter = '"')
    void whatIsSavedIsReadBackInTheSameForm(String path, String quoted) {
        String json = quoted.replace('\'', '"');

        assertThat(maria.put(path, json)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(maria.get(path)).bodyJson().isStrictlyEqualTo(json);
        assertThat(nikos.get(path)).bodyText().doesNotContain("MONDAY", "90", "25");
    }

    @Test
    void aStudentIsAddedListedReadAndDeleted() throws Exception {
        maria.saveWeek();
        long subject = maria.addSubject("Αρχαία");
        long student = maria.addStudent(ANNA, subject);
        String path = STUDENTS + "/" + student;

        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$[0].fullName")
                .isEqualTo("Άννα");
        assertThat(maria.get(path)).bodyJson().isLenientlyEqualTo(maria.student(ANNA, subject)
                .replace(":00\"", ":00:00\""));
        assertThat(maria.delete(path)).hasStatus(HttpStatus.NO_CONTENT);
        assertError(maria.get(path), HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND);
    }

    /** The rule the whole API rests on: an id of another teacher is an id that is not there. */
    @Test
    void anotherTeachersIdsDoNotExist() throws Exception {
        maria.saveWeek();
        nikos.saveWeek();
        long subject = maria.addSubject("Αρχαία");
        String student = STUDENTS + "/" + maria.addStudent(ANNA, subject);

        assertError(nikos.get(student), HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND);
        assertError(nikos.delete(student), HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND);
        assertError(nikos.delete(SUBJECTS + "/" + subject), HttpStatus.NOT_FOUND,
                ErrorCode.NOT_FOUND);
        assertProblem(nikos.post(STUDENTS, maria.student("new@example.gr", subject)),
                "enrollments[0].subjectId", "UNKNOWN_SUBJECT");
        assertEmptyList(nikos.get(STUDENTS));
        assertEmptyList(nikos.get(SUBJECTS));
        assertThat(maria.get(student)).hasStatus(HttpStatus.OK);
    }

    @Test
    void aSubjectIsDeletedOnlyWhenNobodyTakesIt() throws Exception {
        maria.saveWeek();
        long subject = maria.addSubject("Αρχαία");
        long student = maria.addStudent(ANNA, subject);
        String path = SUBJECTS + "/" + subject;

        MvcTestResult refused = maria.delete(path);
        assertError(refused, HttpStatus.CONFLICT, ErrorCode.SUBJECT_IN_USE);
        assertThat(refused).bodyJson().extractingPath("$.students").isEqualTo(1);

        maria.delete(STUDENTS + "/" + student);
        assertThat(maria.delete(path)).hasStatus(HttpStatus.NO_CONTENT);
    }

    /** Whichever check stops the second one, the service's or the database's. */
    @Test
    void aDoubleTapAddsOneStudentAndReportsTheEmailAsTaken() throws Exception {
        maria.saveWeek();
        String student = maria.student(ANNA, maria.addSubject("Αρχαία"));
        Callable<Integer> add = () -> maria.post(STUDENTS, student).getResponse().getStatus();

        assertThat(AtOnce.run(Collections.nCopies(4, add)))
                .containsExactlyInAnyOrder(201, 400, 400, 400);
        assertProblem(maria.post(STUDENTS, student), "email", "DUPLICATE");
    }

    /**
     * Either the student is counted and the subject stays, or the subject is gone and the
     * student is refused. Never both done, which would leave a student without the subject.
     */
    @Test
    void aSubjectDeletedWhileAStudentIsAddedNeverLosesTheEnrollment() throws Exception {
        maria.saveWeek();
        long subject = maria.addSubject("Αρχαία");
        String student = maria.student(ANNA, subject);

        List<Integer> statuses = AtOnce.run(List.of(
                () -> maria.delete(SUBJECTS + "/" + subject).getResponse().getStatus(),
                () -> maria.post(STUDENTS, student).getResponse().getStatus()));

        assertThat(statuses).isIn(List.of(204, 400), List.of(409, 201));
    }

    /** Without the lock, all four would count 29 and be added. */
    @Test
    void fourSubjectsAtOnceDoNotPassTheLimitOfThirty() throws Exception {
        for (int i = 1; i <= 29; i++) {
            maria.addSubject("Μάθημα " + i);
        }
        List<Callable<Integer>> adds = Stream.of("Α", "Β", "Γ", "Δ")
                .<Callable<Integer>>map(name -> () -> maria.post(SUBJECTS,
                        "{\"name\": \"" + name + "\"}").getResponse().getStatus())
                .toList();

        assertThat(AtOnce.run(adds)).containsExactlyInAnyOrder(201, 400, 400, 400);
        assertThat(maria.get(SUBJECTS)).bodyJson().extractingPath("$").asArray().hasSize(30);
    }

    /** Without the lock, each would delete the old week and all four would add theirs. */
    @Test
    void savingTheWeekFourTimesAtOnceKeepsItOnce() throws Exception {
        maria.saveWeek();
        Callable<Integer> save = () -> maria.put(WEEK, """
                {"work": [{"day": "MONDAY", "start": "16:00", "end": "20:00"}],
                 "blocked": [], "makeup": []}
                """).getResponse().getStatus();

        assertThat(AtOnce.run(Collections.nCopies(4, save))).isEqualTo(List.of(204, 204, 204, 204));
        assertThat(maria.get(WEEK)).bodyJson().extractingPath("$.work").asArray().hasSize(1);
    }

    @Test
    void everyWrongFieldIsListedWithItsPlace() {
        MvcTestResult result = maria.put(WEEK, """
                {"work": [{"day": "MONDAY", "start": "20:00", "end": "16:00"},
                          {"day": "MONDAY", "start": "10:05", "end": "11:00"}],
                 "blocked": [], "makeup": []}
                """);

        assertError(result, HttpStatus.BAD_REQUEST, ErrorCode.INVALID_DATA);
        assertThat(result).bodyJson().extractingPath("$.problems").asArray().hasSize(2);
        assertThat(result).bodyJson().extractingPath("$.problems[1].field").isEqualTo("work[1]");
    }

    @Test
    void theFieldsOfTheLoginAreReportedInTheSameForm() {
        assertProblem(logins.requestCode("not-an-email"), "email", "INVALID_EMAIL");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "not json", "[]",
            "{\"work\": [{\"day\": \"SOMEDAY\", \"start\": \"16:00\", \"end\": \"20:00\"}],"
                    + " \"blocked\": [], \"makeup\": []}",
            "{\"work\": [{\"day\": \"MONDAY\", \"start\": \"25:00\", \"end\": \"20:00\"}],"
                    + " \"blocked\": [], \"makeup\": []}"})
    void whatCannotBeReadIsABadRequestThatRepeatsNothing(String json) {
        MvcTestResult result = maria.put(WEEK, json);

        assertError(result, HttpStatus.BAD_REQUEST, ErrorCode.BAD_REQUEST);
        assertThat(result).bodyText().doesNotContain("SOMEDAY", "25:00", "gr.skam");
    }

    /** A mistake of the app must not delete the hours it did not mention. */
    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"work\": []}",
            "{\"wrok\": [], \"work\": [], \"blocked\": [], \"makeup\": []}"})
    void anIncompleteOrMisspelledWeekChangesNothing(String json) {
        maria.saveWeek();

        assertError(maria.put(WEEK, json), HttpStatus.BAD_REQUEST, ErrorCode.BAD_REQUEST);
        assertThat(maria.get(WEEK)).bodyJson().extractingPath("$.work").asArray().hasSize(1);
        assertError(maria.put("/api/travel-times", "{}"), HttpStatus.BAD_REQUEST,
                ErrorCode.BAD_REQUEST);
    }

    @Test
    void aMethodThatIsNotOfferedKeepsItsOwnStatus() {
        assertError(maria.delete(WEEK), HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.BAD_REQUEST);
    }

    /** PostgreSQL would refuse the character 0 with a fault of the server. */
    @Test
    void controlCharactersAreLeftOutOfNames() throws Exception {
        maria.addSubject("Αρ\\u0000χαία\\n");

        assertThat(maria.get(SUBJECTS)).bodyJson().extractingPath("$[0].name")
                .isEqualTo("Αρχαία");
    }

    @Test
    void anIdThatIsNotANumberIsABadRequest() {
        assertError(maria.get(STUDENTS + "/abc"), HttpStatus.BAD_REQUEST, ErrorCode.BAD_REQUEST);
    }

    @Test
    void aPathThatDoesNotExistIsNotFound() {
        assertError(maria.get("/api/not-made-yet"), HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND);
    }

    @Test
    void aNewTeacherIsToldWhatIsMissing() {
        MvcTestResult result = maria.get("/api/readiness");

        assertThat(result).bodyJson().extractingPath("$.ready").isEqualTo(false);
        assertThat(result).bodyJson().extractingPath("$.weekMissing").isEqualTo(true);
    }
}
