package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static gr.skam.tutor.web.TeacherApi.STUDENTS;
import static org.assertj.core.api.Assertions.assertThat;

/** The teacher deletes many students at once, and what the list says to choose them by. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({LoginTestConfig.class, TimetableSteps.class})
class StudentDeletionsApiTest {

    private static final String DELETIONS = STUDENTS + "/deletions";
    private static final String ANNA = "anna@example.gr";
    private static final String ELENI = "eleni@example.gr";
    private static final String KOSTAS = "kostas@example.gr";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final MovableClock clock;
    private final JdbcClient jdbc;
    private final TimetableSteps timetables;
    private final FormApi forms;

    private TeacherApi maria;
    private long subjectId;

    StudentDeletionsApiTest(MockMvcTester mvc, LoginSteps logins, MovableClock clock,
            JdbcClient jdbc, TimetableSteps timetables) {
        this.mvc = mvc;
        this.logins = logins;
        this.clock = clock;
        this.jdbc = jdbc;
        this.timetables = timetables;
        this.forms = new FormApi(mvc, logins);
    }

    @BeforeEach
    void signIn() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        maria.saveWeek();
        subjectId = maria.addSubject("Μαθηματικά");
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    private static String chosen(long... studentIds) {
        return "{\"studentIds\": [%s]}".formatted(Arrays.stream(studentIds)
                .mapToObj(Long::toString).collect(Collectors.joining(", ")));
    }

    private void assertStudents(TeacherApi teacher, long... studentIds) {
        assertThat(teacher.get(STUDENTS)).bodyJson().extractingPath("$[*].id").asArray()
                .containsExactlyInAnyOrder(LongStream.of(studentIds)
                        .mapToObj(Math::toIntExact).toArray());
    }

    @Test
    void theChosenAreDeletedAndTheOthersStay() throws Exception {
        long anna = maria.addStudent(ANNA, subjectId);
        long eleni = maria.addStudent(ELENI, subjectId);
        long kostas = maria.addStudent(KOSTAS, subjectId);

        assertThat(maria.post(DELETIONS, chosen(anna, kostas))).hasStatus(HttpStatus.NO_CONTENT);

        assertStudents(maria, eleni);
    }

    /** After an answer that was lost, the app sends the same request again. */
    @Test
    void thoseAlreadyDeletedAreSkipped() throws Exception {
        long anna = maria.addStudent(ANNA, subjectId);
        long eleni = maria.addStudent(ELENI, subjectId);
        assertThat(maria.delete(STUDENTS + "/" + anna)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(maria.post(DELETIONS, chosen(anna, eleni))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.post(DELETIONS, chosen(anna, eleni))).hasStatus(HttpStatus.NO_CONTENT);

        assertStudents(maria);
    }

    @Test
    void anotherTeachersStudentStays() throws Exception {
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));
        nikos.saveWeek();
        long theirs = nikos.addStudent(ANNA, nikos.addSubject("Φυσική"));
        long mine = maria.addStudent(ANNA, subjectId);

        assertThat(maria.post(DELETIONS, chosen(theirs, mine))).hasStatus(HttpStatus.NO_CONTENT);

        assertStudents(maria);
        assertStudents(nikos, theirs);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"studentIds\": []}", "{\"studentIds\": [null]}"})
    void aRequestThatNamesNobodyIsRefused(String json) {
        MvcTestResult refused = maria.post(DELETIONS, json);

        assertThat(refused).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(refused).bodyJson().extractingPath("$.code").isEqualTo("INVALID_DATA");
    }

    @Test
    void moreThanATeacherMayHaveIsRefusedAndNobodyIsDeleted() throws Exception {
        long anna = maria.addStudent(ANNA, subjectId);

        assertThat(maria.post(DELETIONS, chosen(LongStream.rangeClosed(anna, anna + 100)
                .toArray()))).hasStatus(HttpStatus.BAD_REQUEST);

        assertStudents(maria, anna);
    }

    @Test
    void onlyASignedInTeacherDeletes() {
        assertThat(mvc.post().uri(DELETIONS).contentType(MediaType.APPLICATION_JSON)
                .content(chosen(1))).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private void assertFromForm(long studentId, boolean expected) {
        assertThat(maria.get(STUDENTS)).bodyJson()
                .extractingPath("$[?(@.id == " + studentId + ")].fromForm").asArray()
                .containsExactly(expected);
    }

    /** One the teacher added, who confirmed later through a link, did not come from the form. */
    @Test
    void theListTellsWhoCameFromTheForm() throws Exception {
        long anna = maria.addStudent(ANNA, subjectId);
        String handedOver = FormApi.token(
                maria.post(STUDENTS + "/" + anna + "/answer-link", ""), HttpStatus.OK);
        clock.advance(Duration.ofMinutes(1));
        assertThat(forms.change(handedOver, maria.student(ANNA, subjectId), true))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(forms.submit(FormApi.open(maria), maria.student(ELENI, subjectId), true))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertFromForm(anna, false);
        assertFromForm(idOf(ELENI), true);
    }

    @Test
    void whoCameFromTheFormStillDidAfterChangingTheirAnswer() throws Exception {
        String personal = forms.join(FormApi.open(maria), maria.student(ANNA, subjectId));
        clock.advance(Duration.ofMinutes(1));

        assertThat(forms.change(personal, maria.student(ANNA, subjectId, "16:00", "18:00"), true))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertFromForm(idOf(ANNA), true);
    }

    private long idOf(String email) {
        return jdbc.sql("select id from student where email = :email")
                .param("email", email).query(Long.class).single();
    }

    private void addOnceAWeek(String email, String start, String end)
            throws UnsupportedEncodingException {
        assertThat(maria.post(STUDENTS, maria.student(email, subjectId, start, end)
                .replace("\"lessonsPerWeek\": 2", "\"lessonsPerWeek\": 1")))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void theListTellsWhoIsInTheTimetableWhichThenNeedsRebuilding() throws Exception {
        assertThat(maria.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        addOnceAWeek(ANNA, "17:00", "18:00");
        Long teacherId = jdbc.sql("select id from teacher where email = :email")
                .param("email", LoginSteps.EMAIL).query(Long.class).single();
        timetables.use(teacherId);
        addOnceAWeek(ELENI, "18:00", "19:00");

        String list = maria.get(STUDENTS).getResponse().getContentAsString();
        assertThat(JsonPath.<Iterable<Integer>>read(list, "$[?(@.inTimetable == true)].id"))
                .containsExactly(Math.toIntExact(idOf(ANNA)));

        assertThat(maria.post(DELETIONS, chosen(idOf(ANNA), idOf(ELENI))))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(timetables.active(teacherId).needsRebuild()).isTrue();
    }
}
