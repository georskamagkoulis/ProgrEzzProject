package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.jayway.jsonpath.JsonPath;
import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.service.TeacherService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** The requests of signing in, and two teachers to send them. */
class LoginSteps {

    static final String EMAIL = "login-api@example.gr";
    static final String OTHER_EMAIL = "login-api-other@example.gr";

    private static final List<String> EMAILS = List.of(EMAIL, OTHER_EMAIL);

    private static final AtomicInteger ADDRESSES = new AtomicInteger();

    /** A code from the email, with the secret of the request that asked for it. */
    record Received(String requestId, String code) {

        /** The secret in the answer to {@link LoginSteps#requestCode}. */
        static String requestIdOf(MvcTestResult answer) throws UnsupportedEncodingException {
            assertThat(answer).hasStatus(HttpStatus.OK);
            return JsonPath.read(answer.getResponse().getContentAsString(), "$.requestId");
        }
    }

    private final MockMvcTester mvc;
    private final CodeInbox inbox;
    private final TeacherService teachers;
    private final JdbcClient jdbc;
    private final MovableClock clock;

    LoginSteps(MockMvcTester mvc, CodeInbox inbox, TeacherService teachers, JdbcClient jdbc,
            MovableClock clock) {
        this.mvc = mvc;
        this.inbox = inbox;
        this.teachers = teachers;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** A day later, as the emails a student got in an earlier test still count for that day. */
    void registerTeachers() {
        clock.advance(Duration.ofDays(1));
        teachers.register(new TeacherInput("Μαρία", EMAIL));
        teachers.register(new TeacherInput("Νίκος", OTHER_EMAIL));
        // Both work in every ready region.
        jdbc.sql("""
                insert into teacher_region (teacher_id, region_id)
                select t.id, r.id from teacher t cross join region r
                where t.email in (:emails) and r.teacher_id is null
                """).param("emails", EMAILS).update();
    }

    void deleteTeachers() {
        jdbc.sql("delete from teacher where email in (:emails)")
                .param("emails", EMAILS).update();
    }

    /** From a new address each time, so that the limits per address never get in the way. */
    MvcTestResult post(String path, String json) {
        int number = ADDRESSES.incrementAndGet();
        return mvc.post().uri(path)
                .remoteAddress("10.0.%d.%d".formatted(number / 256, number % 256))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json).exchange();
    }

    MvcTestResult requestCode(String email) {
        return post("/api/login/code", "{\"email\": \"%s\"}".formatted(email));
    }

    Received receiveCode(String email) throws InterruptedException, UnsupportedEncodingException {
        String requestId = Received.requestIdOf(requestCode(email));
        return new Received(requestId, inbox.next(email));
    }

    MvcTestResult login(String requestId, String code) {
        return post("/api/login",
                "{\"requestId\": \"%s\", \"code\": \"%s\"}".formatted(requestId, code));
    }

    MvcTestResult login(Received received) {
        return login(received.requestId(), received.code());
    }

    String signIn(String email) throws InterruptedException, UnsupportedEncodingException {
        MvcTestResult result = login(receiveCode(email));
        assertThat(result).hasStatus(HttpStatus.OK);
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    StudentMail studentMail() {
        return new StudentMail(jdbc);
    }

    MvcTestResult me(String token) {
        return mvc.get().uri("/api/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }
}
