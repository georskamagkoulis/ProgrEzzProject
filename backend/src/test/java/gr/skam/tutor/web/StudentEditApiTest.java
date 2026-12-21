package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.util.Locale;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static gr.skam.tutor.web.TeacherApi.STUDENTS;
import static org.assertj.core.api.Assertions.assertThat;

/** The teacher corrects a student's data, by the same checks as when adding one. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class StudentEditApiTest {

    private static final String ANNA = "anna@example.gr";
    private static final String ELENI = "eleni@example.gr";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final JdbcClient jdbc;

    private TeacherApi maria;
    private long subject;

    StudentEditApiTest(MockMvcTester mvc, LoginSteps logins, JdbcClient jdbc) {
        this.mvc = mvc;
        this.logins = logins;
        this.jdbc = jdbc;
    }

    @BeforeEach
    void signIn() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        maria.saveWeek();
        subject = maria.addSubject("Αρχαία");
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    private String path(long studentId) {
        return STUDENTS + "/" + studentId;
    }

    /** The student's data in another region than the first, as the teacher would send it. */
    private String movedTo(String email) throws UnsupportedEncodingException {
        String regions = maria.get("/api/regions").getResponse().getContentAsString();
        Integer first = JsonPath.read(regions, "$[0].id");
        Integer other = JsonPath.read(regions, "$[1].id");
        return maria.student(email, subject)
                .replace("\"regionId\": " + first, "\"regionId\": " + other);
    }

    @Test
    void theTeacherCorrectsTheNameTheEmailAndTheRegion() throws Exception {
        long anna = maria.addStudent(ANNA, subject);
        String corrected = movedTo("anna.k@example.gr")
                .replace("\"Άννα\"", "\"Άννα Κ.\"")
                .replace("\"LYK_C\"", "\"LYK_B\"");

        assertThat(maria.put(path(anna), corrected)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(maria.get(path(anna))).bodyJson()
                .isLenientlyEqualTo(corrected.replace(":00\"", ":00:00\""));
    }

    @Test
    void theSameDataAgainKeepsTheStudentsOwnEmail() throws Exception {
        long anna = maria.addStudent(ANNA, subject);

        assertThat(maria.put(path(anna), maria.student(ANNA, subject)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$").asArray().hasSize(1);
    }

    @Test
    void anEmailOfAnotherStudentIsReportedWithEveryOtherProblem() throws Exception {
        maria.addStudent(ANNA, subject);
        long eleni = maria.addStudent(ELENI, subject);
        String wrong = maria.student(ANNA, subject).replace("\"Άννα\"", "\"\"");

        MvcTestResult refused = maria.put(path(eleni), wrong);

        assertThat(refused).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(refused).bodyJson().extractingPath("$.problems[*].field").asArray()
                .containsExactlyInAnyOrder("email", "fullName");
        assertThat(refused).bodyJson().extractingPath("$.problems[?(@.field == 'email')].code")
                .asArray().containsExactly("DUPLICATE");
        assertThat(maria.get(path(eleni))).bodyJson().extractingPath("$.email")
                .isEqualTo(ELENI);
    }

    @Test
    void anEmailOfAnotherStudentInCapitalsIsStillTaken() throws Exception {
        maria.addStudent(ANNA, subject);
        long eleni = maria.addStudent(ELENI, subject);

        MvcTestResult refused = maria.put(path(eleni),
                maria.student(ANNA.toUpperCase(Locale.ROOT), subject));

        assertThat(refused).bodyJson().extractingPath("$.problems[0].code")
                .isEqualTo("DUPLICATE");
    }

    /** Only the student, or their parent, confirms what is stored about them. */
    @Test
    void aCorrectionByTheTeacherConfirmsNothing() throws Exception {
        long anna = maria.addStudent(ANNA, subject);

        assertThat(maria.put(path(anna), movedTo(ANNA))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(jdbc.sql("select count(*) from student where id = :id and confirmed_at is null")
                .param("id", anna).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void anotherTeachersStudentIsNotThere() throws Exception {
        long anna = maria.addStudent(ANNA, subject);
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));

        MvcTestResult refused = nikos.put(path(anna), movedTo(ANNA));

        assertThat(refused).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(maria.get(path(anna))).bodyJson()
                .isLenientlyEqualTo(maria.student(ANNA, subject).replace(":00\"", ":00:00\""));
    }

    @Test
    void anUnknownRegionIsReported() throws Exception {
        long anna = maria.addStudent(ANNA, subject);
        String unknown = maria.student(ANNA, subject)
                .replaceFirst("\"regionId\": \\d+", "\"regionId\": 987654");

        MvcTestResult refused = maria.put(path(anna), unknown);

        assertThat(refused).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(refused).bodyJson().extractingPath("$.problems[0].code")
                .isEqualTo("UNKNOWN_REGION");
    }
}
