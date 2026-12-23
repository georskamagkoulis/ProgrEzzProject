package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** The requests of one signed-in teacher, with ready data for a small week. */
final class TeacherApi {

    static final String STUDENTS = "/api/students";
    static final String SUBJECTS = "/api/subjects";
    static final String WEEK = "/api/week";

    private final MockMvcTester mvc;
    private final String token;

    TeacherApi(MockMvcTester mvc, String token) {
        this.mvc = mvc;
        this.token = token;
    }

    MvcTestResult get(String path) {
        return send(HttpMethod.GET, path, "");
    }

    MvcTestResult delete(String path) {
        return send(HttpMethod.DELETE, path, "");
    }

    MvcTestResult post(String path, String json) {
        return send(HttpMethod.POST, path, json);
    }

    MvcTestResult put(String path, String json) {
        return send(HttpMethod.PUT, path, json);
    }

    private MvcTestResult send(HttpMethod method, String path, String json) {
        return mvc.method(method).uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    /** Tuesday 16:00 to 20:00, with Friday 10:00 to 12:00 to spare. */
    void saveWeek() {
        assertThat(put(WEEK, """
                {"work": [{"day": "TUESDAY", "start": "16:00", "end": "20:00"}],
                 "blocked": [],
                 "makeup": [{"day": "FRIDAY", "start": "10:00", "end": "12:00"}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
    }

    long addSubject(String name) throws UnsupportedEncodingException {
        return created(post(SUBJECTS, "{\"name\": \"%s\"}".formatted(name)));
    }

    /** A valid student who takes the subject, on Tuesday 17:00 to 19:00. */
    String student(String email, long subjectId) throws UnsupportedEncodingException {
        return student(email, subjectId, "17:00", "19:00");
    }

    /** The same student, who can come on Tuesday between these times. */
    String student(String email, long subjectId, String start, String end)
            throws UnsupportedEncodingException {
        Integer region = JsonPath.read(
                get("/api/regions").getResponse().getContentAsString(), "$[0].id");
        return """
                {"fullName": "Άννα", "email": "%s", "grade": "LYK_C", "regionId": %d,
                 "enrollments": [{"subjectId": %d, "lessonsPerWeek": 2,
                                  "groupPreference": "EITHER"}],
                 "preferences": [{"day": "TUESDAY", "start": "%s", "end": "%s"}],
                 "makeup": [{"day": "FRIDAY", "start": "10:00", "end": "11:00"}]}
                """.formatted(email, region, subjectId, start, end);
    }

    long addStudent(String email, long subjectId) throws UnsupportedEncodingException {
        return created(post(STUDENTS, student(email, subjectId)));
    }

    private static long created(MvcTestResult result) throws UnsupportedEncodingException {
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id");
    }
}
