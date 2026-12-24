package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import gr.skam.tutor.entity.EmailKind;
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

/** The button that emails students their weekly hours, and whom it finds to tell. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({LoginTestConfig.class, TimetableSteps.class})
class HoursNewsApiTest {

    private static final String EMAILS = "/api/timetables/active/emails";
    private static final String ANNA = "anna@example.gr";
    private static final String ELENI = "eleni@example.gr";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final JdbcClient jdbc;
    private final TimetableSteps timetables;

    private TeacherApi maria;
    private FormApi forms;
    private Long teacherId;
    private long maths;
    private String form;

    HoursNewsApiTest(MockMvcTester mvc, LoginSteps logins, JdbcClient jdbc,
            TimetableSteps timetables) {
        this.mvc = mvc;
        this.logins = logins;
        this.jdbc = jdbc;
        this.timetables = timetables;
    }

    @BeforeEach
    void annaJoinsAndConfirms() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        maria.saveWeek();
        assertThat(maria.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}, {"groupSize": 2, "minutes": 90}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        teacherId = jdbc.sql("select id from teacher where email = :email")
                .param("email", LoginSteps.EMAIL).query(Long.class).single();
        maths = maria.addSubject("Μαθηματικά");
        forms = new FormApi(mvc, logins);
        form = FormApi.open(maria);
        forms.join(form, annaAt("17:00", "18:00"));
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    /** Anna, alone once a week on Tuesday between these times. */
    private String annaAt(String start, String end) throws UnsupportedEncodingException {
        return student(ANNA, start, end).replace("EITHER", "ALONE");
    }

    private String student(String email, String start, String end)
            throws UnsupportedEncodingException {
        return maria.student(email, maths, start, end)
                .replace("\"lessonsPerWeek\": 2", "\"lessonsPerWeek\": 1");
    }

    private String news() throws UnsupportedEncodingException {
        MvcTestResult result = maria.get(EMAILS);
        assertThat(result).hasStatusOk();
        return result.getResponse().getContentAsString();
    }

    private void assertNobodyToEmail() throws UnsupportedEncodingException {
        assertThat(JsonPath.<List<Object>>read(news(), "$.toEmail")).isEmpty();
    }

    /** What the app sends after showing this news. */
    private static String seen(String news) {
        return "{\"timetableId\": %d, \"needsRebuild\": %b, \"studentIds\": %s}".formatted(
                JsonPath.<Integer>read(news, "$.timetableId"),
                JsonPath.<Boolean>read(news, "$.needsRebuild"),
                JsonPath.<List<Integer>>read(news, "$.toEmail[*].id"));
    }

    private void send() throws UnsupportedEncodingException {
        assertThat(maria.post(EMAILS, seen(news()))).hasStatus(HttpStatus.ACCEPTED);
    }

    private int idOf(String email) {
        return jdbc.sql("select id from student where email = :email and teacher_id = :teacher")
                .param("email", email).param("teacher", teacherId)
                .query(Integer.class).single();
    }

    /** Anna's data from now on; the timetable stays until another is used. */
    private void changeAnna(String student) {
        assertThat(maria.put(STUDENTS + "/" + idOf(ANNA), student))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void nothingIsSentUntilTheTeacherAsksAndThenOnce() throws Exception {
        assertThat(maria.get(EMAILS)).hasStatus(HttpStatus.NOT_FOUND);
        timetables.use(teacherId);
        assertThat(logins.studentMail().hoursTo(ANNA)).isEmpty();

        String news = news();
        assertThat(maria.post(EMAILS, seen(news))).hasStatus(HttpStatus.ACCEPTED);

        assertThat(logins.studentMail().hoursTo(ANNA)).get().asString()
                .contains("Μαρία", "Τρίτη 17:00-18:00: Μαθηματικά (")
                .doesNotContain("σε ομάδα", "ομαδικά");
        assertNobodyToEmail();
        // A second press still sends what the first one saw.
        assertThat(maria.post(EMAILS, seen(news))).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.code").isEqualTo("CHANGED_MEANWHILE");
    }

    @Test
    void anUnconfirmedAddressGetsNothingAndTheTeacherSeesWho() throws Exception {
        maria.addStudent(ELENI, maths);
        timetables.use(teacherId);

        assertThat(JsonPath.<List<Integer>>read(news(), "$.toEmail[*].id"))
                .containsExactly(idOf(ANNA));
        assertThat(JsonPath.<List<Integer>>read(news(), "$.unconfirmed[*].id"))
                .containsExactly(idOf(ELENI));
        send();

        assertThat(logins.studentMail().hoursTo(ELENI)).isEmpty();
        assertThat(JsonPath.<List<Object>>read(news(), "$.unconfirmed")).hasSize(1);
    }

    @Test
    void afterAnotherTimetableOnlyThoseWithOtherHoursAreTold() throws Exception {
        forms.join(form, student(ELENI, "19:00", "20:00").replace("Άννα", "Ελένη"));
        timetables.use(teacherId);
        send();
        // The same hours in a new timetable are no news.
        timetables.use(teacherId);
        assertNobodyToEmail();

        changeAnna(annaAt("16:00", "17:00"));
        assertNobodyToEmail();
        timetables.use(teacherId);

        assertThat(JsonPath.<List<String>>read(news(), "$.toEmail[*].fullName"))
                .containsExactly("Άννα");
        send();
        assertThat(logins.studentMail().hoursTo(ANNA)).get().asString()
                .contains("Τρίτη 16:00-17:00").doesNotContain("17:00-18:00");
    }

    /** Or the student would wait for a lesson that nobody comes to give. */
    @Test
    void aStudentWhoLostTheirOnlyLessonIsToldOnce() throws Exception {
        timetables.use(teacherId);
        send();
        String before = news();
        deleteAnnasLessons();

        String news = news();
        // The teacher has not seen that lessons are missing.
        assertThat(maria.post(EMAILS, seen(before))).hasStatus(HttpStatus.CONFLICT);
        assertThat(JsonPath.<Boolean>read(news, "$.toEmail[0].hasLessons")).isFalse();
        assertThat(JsonPath.<Boolean>read(news, "$.needsRebuild")).isTrue();
        send();

        assertThat(logins.studentMail().hoursTo(ANNA)).get().asString()
                .contains("Δεν έχεις πια μάθημα");
        assertNobodyToEmail();
    }

    @Test
    void aStudentWhoseEmailWasGivenUpIsToldAgain() throws Exception {
        timetables.use(teacherId);
        send();
        assertNobodyToEmail();

        logins.studentMail().giveUp(ANNA, EmailKind.WEEKLY_HOURS);
        assertThat(JsonPath.<List<Object>>read(news(), "$.toEmail")).hasSize(1);
        send();

        assertThat(logins.studentMail().hoursTo(ANNA)).get().asString().contains("Τρίτη");
        assertNobodyToEmail();
    }

    @Test
    void aNewAddressHasNotBeenTold() throws Exception {
        timetables.use(teacherId);
        send();

        changeAnna(annaAt("17:00", "18:00").replace(ANNA, ELENI));

        assertNobodyToEmail();
        assertThat(JsonPath.<List<Object>>read(news(), "$.unconfirmed")).hasSize(1);
        assertThat(logins.studentMail().hoursTo(ANNA)).isEmpty();
    }

    /** As the database does when the subject, or the host of a group, is deleted. */
    private void deleteAnnasLessons() {
        jdbc.sql("delete from timetable_lesson where host_student_id = :anna")
                .param("anna", idOf(ANNA)).update();
    }

    /** The email that said so was waiting for the old address, and went with it. */
    @Test
    void aNewAddressIsToldThatThereAreNoLessonsAnyMore() throws Exception {
        timetables.use(teacherId);
        send();
        deleteAnnasLessons();
        send();

        changeAnna(annaAt("17:00", "18:00").replace(ANNA, ELENI));

        assertThat(JsonPath.<List<Boolean>>read(news(), "$.unconfirmed[*].hasLessons"))
                .containsExactly(false);
    }

    @Test
    void anAddressChangedAndChangedBackHasNotBeenTold() throws Exception {
        timetables.use(teacherId);
        send();

        changeAnna(annaAt("17:00", "18:00").replace(ANNA, ELENI));
        assertThat(maria.put(STUDENTS + "/" + idOf(ELENI), annaAt("17:00", "18:00")))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(logins.studentMail().hoursTo(ANNA)).isEmpty();
        assertThat(JsonPath.<List<Object>>read(news(), "$.unconfirmed")).hasSize(1);
    }

    /** Skam's decision: the others' homes are not told by email. */
    @Test
    void aGroupIsToldWithItsRegionButNotAtWhoseHomeItIs() throws Exception {
        changeAnna(student(ANNA, "17:00", "19:00").replace("EITHER", "GROUP"));
        forms.join(form, student(ELENI, "17:00", "19:00").replace("EITHER", "GROUP")
                .replace("Άννα", "Ελένη"));
        timetables.use(teacherId);

        send();

        for (String address : List.of(ANNA, ELENI)) {
            assertThat(logins.studentMail().hoursTo(address)).get().asString()
                    .contains("Μαθηματικά, σε ομάδα (", "σε ποιο σπίτι")
                    .doesNotContain("Άννα", "Ελένη");
        }
        assertNobodyToEmail();

        // The same hour and region at the other's home, as another timetable may have it.
        jdbc.sql("""
                update timetable_lesson
                set host_student_id = case when host_student_id = :anna then :eleni else :anna end
                where host_student_id in (:anna, :eleni)
                """).param("anna", idOf(ANNA)).param("eleni", idOf(ELENI)).update();
        assertThat(JsonPath.<List<Object>>read(news(), "$.toEmail")).hasSize(2);
    }

    @Test
    void anotherTeacherNeitherSeesNorSendsThem() throws Exception {
        timetables.use(teacherId);
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));

        assertThat(nikos.get(EMAILS)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.post(EMAILS, seen(news()))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(maria.post(EMAILS, "{\"needsRebuild\": false, \"studentIds\": []}"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        assertThat(logins.studentMail().hoursTo(ANNA)).isEmpty();
    }
}
