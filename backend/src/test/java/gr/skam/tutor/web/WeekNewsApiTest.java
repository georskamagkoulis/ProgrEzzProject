package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.LocalDate;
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The button that emails students the changes of one week. Άννα has one lesson, on Tuesday 17:00
 * to 18:00, and can make it up on Friday 10:00 to 11:00.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({LoginTestConfig.class, TimetableSteps.class})
class WeekNewsApiTest {

    private static final String WEEK_EMAILS = "/api/emails/weeks";
    private static final String UNSENT = "/api/emails/unsent";
    private static final String ANNA = "anna-week@example.gr";
    private static final String ELENI = "eleni-week@example.gr";
    private static final String TO_EMAIL = "$[0].toEmail";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final JdbcClient jdbc;
    private final TimetableSteps timetables;
    private final MovableClock clock;

    private TeacherApi maria;
    private Long teacherId;
    private LocalDate nextWeek;

    WeekNewsApiTest(MockMvcTester mvc, LoginSteps logins, JdbcClient jdbc,
            TimetableSteps timetables, MovableClock clock) {
        this.mvc = mvc;
        this.logins = logins;
        this.jdbc = jdbc;
        this.timetables = timetables;
        this.clock = clock;
    }

    @BeforeEach
    void annaHasALesson() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        maria.saveWeek();
        assertThat(maria.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        teacherId = jdbc.sql("select id from teacher where email = :email")
                .param("email", LoginSteps.EMAIL).query(Long.class).single();
        new FormApi(mvc, logins).join(FormApi.open(maria),
                annaWith(ANNA, maria.addSubject("Μαθηματικά")));
        timetables.use(teacherId);
        nextWeek = LocalDate.parse(JsonPath.read(body(maria.get("/api/weeks/current")),
                "$.weekStart")).plusWeeks(1);
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    private String annaWith(String email, long subject) throws UnsupportedEncodingException {
        return maria.student(email, subject, "17:00", "18:00")
                .replace("\"lessonsPerWeek\": 2", "\"lessonsPerWeek\": 1");
    }

    private static String body(MvcTestResult result) throws UnsupportedEncodingException {
        assertThat(result).hasStatusOk();
        return result.getResponse().getContentAsString();
    }

    private String news() throws UnsupportedEncodingException {
        return body(maria.get(WEEK_EMAILS));
    }

    private void assertNoNews() throws UnsupportedEncodingException {
        assertThat(JsonPath.<List<Object>>read(news(), "$")).isEmpty();
    }

    /** What the app sends after showing the first week of this news. */
    private static String seen(String news) {
        return "{\"weekStart\": \"%s\", \"studentIds\": %s}".formatted(
                JsonPath.<String>read(news, "$[0].weekStart"),
                JsonPath.<List<Integer>>read(news, TO_EMAIL + "[*].id"));
    }

    private void send() throws UnsupportedEncodingException {
        assertThat(maria.post(WEEK_EMAILS, seen(news()))).hasStatus(HttpStatus.ACCEPTED);
    }

    private void undo(LocalDate week) {
        assertThat(maria.delete("/api/weeks/" + week + "/changes"))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    private static String date(LocalDate date) {
        return date.getDayOfMonth() + "/" + date.getMonthValue();
    }

    @Test
    void aChangeIsToldOnceWhenTheTeacherAsks() throws Exception {
        assertNoNews();
        timetables.confirmCancellation(teacherId, nextWeek, true);
        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).isEmpty();

        String news = news();
        assertThat(JsonPath.<Boolean>read(news, TO_EMAIL + "[0].hasChanges")).isTrue();
        assertThat(maria.post(WEEK_EMAILS, seen(news))).hasStatus(HttpStatus.ACCEPTED);

        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).get().asString()
                .contains("Μαρία", "Μαθηματικά, Τρίτη " + date(nextWeek.plusDays(1))
                        + " 17:00-18:00: θα γίνει Παρασκευή " + date(nextWeek.plusDays(4))
                        + " 10:00-11:00");
        assertThat(jdbc.sql("select subject from outgoing_email where kind = 'WEEK_CHANGES' "
                + "and recipient = :anna").param("anna", ANNA).query(String.class).single())
                .doesNotContainPattern("\\d");
        assertNoNews();
        // A second press still sends what the first one saw.
        assertThat(maria.post(WEEK_EMAILS, seen(news))).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.code").isEqualTo("CHANGED_MEANWHILE");
    }

    @Test
    void changesTakenBackAreToldOnlyToWhoKnewOfThem() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, false);
        undo(nextWeek);
        assertNoNews();

        timetables.confirmCancellation(teacherId, nextWeek, false);
        send();
        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).get().asString()
                .contains("17:00-18:00: δεν θα γίνει");
        undo(nextWeek);

        assertThat(JsonPath.<Boolean>read(news(), TO_EMAIL + "[0].hasChanges")).isFalse();
        send();
        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).get().asString()
                .contains("δεν ισχύουν πια",
                        "Μαθηματικά, Τρίτη " + date(nextWeek.plusDays(1)) + " 17:00-18:00")
                .doesNotContain("δεν θα γίνει");
        assertNoNews();

        // Else the student would stay at home on Tuesday.
        logins.studentMail().giveUp(ANNA, EmailKind.WEEK_CHANGES);
        assertThat(JsonPath.<Boolean>read(news(), TO_EMAIL + "[0].hasChanges")).isFalse();
    }

    @Test
    void theEmailsOfTwoWeeksDoNotReplaceEachOther() throws Exception {
        LocalDate later = nextWeek.plusWeeks(1);
        timetables.confirmCancellation(teacherId, later, false);
        timetables.confirmCancellation(teacherId, nextWeek, false);

        assertThat(JsonPath.<List<String>>read(news(), "$[*].weekStart"))
                .containsExactly(nextWeek.toString(), later.toString());
        send();
        assertThat(JsonPath.<List<String>>read(news(), "$[*].weekStart"))
                .containsExactly(later.toString());
        send();

        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).isPresent();
        assertThat(logins.studentMail().weekTo(ANNA, later)).isPresent();
    }

    /** Its usual time is past, but the student waits for Friday. */
    @Test
    void aLessonMadeUpAndThenCancelledIsStillNewsAfterItsUsualTime() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, true);
        send();
        moveToWednesday();
        assertNoNews();

        timetables.confirmCancellation(teacherId, nextWeek, false);
        send();

        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).get().asString()
                .contains("17:00-18:00: δεν θα γίνει").doesNotContain("Παρασκευή");
        logins.studentMail().giveUp(ANNA, EmailKind.WEEK_CHANGES);
        assertThat(JsonPath.<List<Object>>read(news(), TO_EMAIL)).hasSize(1);
    }

    @Test
    void aChangeThatIsPastIsNotToldForTheFirstTime() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, false);
        moveToWednesday();

        assertNoNews();
    }

    /** Neither a new address nor another timetable makes it matter again. */
    @Test
    void aChangeThatWasToldAndIsPastIsNoNewsAnyMore() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, false);
        send();
        logins.studentMail().giveUp(ANNA, EmailKind.WEEK_CHANGES);
        moveToWednesday();

        assertNoNews();
        changeAnna(annaWith(ELENI, subject()));
        assertNoNews();
        timetables.use(teacherId);
        assertNoNews();
    }

    private void moveToWednesday() {
        clock.advance(Duration.between(clock.instant(),
                nextWeek.plusDays(2).atTime(12, 0).atZone(clock.getZone()).toInstant()));
    }

    private long subject() {
        return jdbc.sql("select id from subject where teacher_id = :teacher")
                .param("teacher", teacherId).query(Long.class).single();
    }

    private void changeAnna(String student) throws UnsupportedEncodingException {
        int id = JsonPath.read(body(maria.get(TeacherApi.STUDENTS)), "$[0].id");
        assertThat(maria.put(TeacherApi.STUDENTS + "/" + id, student))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    /** Another timetable takes the changes of the old one with it. */
    @Test
    void changesLostWithTheirTimetableAreTakenBack() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, true);
        send();

        changeAnna(maria.student(ANNA, subject(), "18:30", "19:30")
                .replace("\"lessonsPerWeek\": 2", "\"lessonsPerWeek\": 1"));
        timetables.use(teacherId);

        assertThat(JsonPath.<List<Boolean>>read(news(), TO_EMAIL + "[*].hasChanges"))
                .containsExactly(false);
        send();
        // The new hour, which the student may not have been told yet.
        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).get().asString()
                .contains("18:30-19:30").doesNotContain("17:00", "Παρασκευή");
    }

    @Test
    void aSubjectDeletedAfterTheEmailLeavesNoLesson() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, true);
        send();

        long maths = subject();
        // A subject that a student takes is not deleted.
        changeAnna(annaWith(ANNA, maria.addSubject("Φυσική")));
        assertThat(maria.delete(TeacherApi.SUBJECTS + "/" + maths))
                .hasStatus(HttpStatus.NO_CONTENT);
        send();

        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).get().asString()
                .contains("Δεν έχεις μάθημα εκείνη την εβδομάδα");
    }

    @Test
    void everyoneInAGroupIsToldWithoutTheNamesOfTheOthers() throws Exception {
        assertThat(maria.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}, {"groupSize": 2, "minutes": 60}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        String together = annaWith(ANNA, subject()).replace("EITHER", "GROUP");
        changeAnna(together);
        new FormApi(mvc, logins).join(FormApi.open(maria),
                together.replace(ANNA, ELENI).replace("Άννα", "Ελένη"));
        timetables.use(teacherId);

        timetables.confirmCancellation(teacherId, nextWeek, true);
        send();

        for (String address : List.of(ANNA, ELENI)) {
            assertThat(logins.studentMail().weekTo(address, nextWeek)).get().asString()
                    .contains("θα γίνει Παρασκευή", "10:00-11:00")
                    .doesNotContain("Άννα", "Ελένη");
        }
    }

    @Test
    void aNewAddressIsNotConfirmedAndHasNotBeenTold() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, false);
        send();
        String students = body(maria.get(TeacherApi.STUDENTS));
        int id = JsonPath.read(students, "$[0].id");

        changeAnna(annaWith(ELENI, subject()));

        assertThat(logins.studentMail().weekTo(ANNA, nextWeek)).isEmpty();
        assertThat(JsonPath.<List<Object>>read(news(), TO_EMAIL)).isEmpty();
        assertThat(JsonPath.<List<Integer>>read(news(), "$[0].unconfirmed[*].id"))
                .containsExactly(id);
    }

    @Test
    void anEmailGivenUpIsShownUntilItIsSentAgain() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, false);
        send();
        assertThat(JsonPath.<List<Object>>read(body(maria.get(UNSENT)), "$")).isEmpty();

        logins.studentMail().giveUp(ANNA, EmailKind.WEEK_CHANGES);

        String unsent = body(maria.get(UNSENT));
        assertThat(JsonPath.<String>read(unsent, "$[0].fullName")).isEqualTo("Άννα");
        assertThat(JsonPath.<String>read(unsent, "$[0].kind")).isEqualTo("WEEK_CHANGES");
        assertThat(JsonPath.<String>read(unsent, "$[0].weekStart"))
                .isEqualTo(nextWeek.toString());
        assertThat(JsonPath.<Boolean>read(unsent, "$[0].givenUp")).isTrue();
        send();
        assertThat(JsonPath.<List<Object>>read(body(maria.get(UNSENT)), "$")).isEmpty();
        assertNoNews();
    }

    @Test
    void anotherTeacherNeitherSeesNorSendsThem() throws Exception {
        timetables.confirmCancellation(teacherId, nextWeek, false);
        String seen = seen(news());
        send();
        logins.studentMail().giveUp(ANNA, EmailKind.WEEK_CHANGES);
        TeacherApi nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));

        assertThat(JsonPath.<List<Object>>read(body(nikos.get(WEEK_EMAILS)), "$")).isEmpty();
        assertThat(JsonPath.<List<Object>>read(body(nikos.get(UNSENT)), "$")).isEmpty();
        assertThat(nikos.post(WEEK_EMAILS, seen)).hasStatus(HttpStatus.CONFLICT);
        assertThat(maria.post(WEEK_EMAILS, "{\"studentIds\": []}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri(WEEK_EMAILS)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri(UNSENT)).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
