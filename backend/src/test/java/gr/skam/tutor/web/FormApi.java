package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** The requests of students, who have only a link. */
final class FormApi {

    static final String FORM_LINK = "/api/form-link";

    private static final String ANSWER_PATH = "/api/answer";
    private static final String ANSWER_TOKEN = "X-Answer-Token";

    private final MockMvcTester mvc;
    private final LoginSteps anyone;

    FormApi(MockMvcTester mvc, LoginSteps anyone) {
        this.mvc = mvc;
        this.anyone = anyone;
    }

    /** Opens a teacher's form and returns the secret part of its link. */
    static String open(TeacherApi teacher) throws UnsupportedEncodingException {
        return token(teacher.put(FORM_LINK, "{\"open\": true}"), HttpStatus.OK);
    }

    static String token(MvcTestResult result, HttpStatus expected)
            throws UnsupportedEncodingException {
        assertThat(result).hasStatus(expected);
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    MvcTestResult form(String link) {
        return mvc.get().uri("/api/form/{link}", link).exchange();
    }

    MvcTestResult submit(String link, String student, boolean confirmed) {
        return anyone.post("/api/form/" + link, answer(student, confirmed));
    }

    /**
     * Fills in the form and returns the secret part of the student's personal link, after
     * confirming the email with it.
     */
    String join(String link, String student) {
        assertThat(submit(link, student, true)).hasStatus(HttpStatus.NO_CONTENT);
        String personalLink = anyone.studentMail().linkTo(JsonPath.read(student, "$.email"));
        assertThat(mvc.post().uri(ANSWER_PATH + "/email-confirmation")
                .header(ANSWER_TOKEN, personalLink)).hasStatus(HttpStatus.NO_CONTENT);
        return personalLink;
    }

    MvcTestResult answer(String personalLink) {
        return send(HttpMethod.GET, personalLink, "");
    }

    /** Changes an answer without confirming again, as the page does for who joined with it. */
    MvcTestResult change(String personalLink, String student) {
        return change(personalLink, student, false);
    }

    MvcTestResult change(String personalLink, String student, boolean confirmed) {
        return send(HttpMethod.PUT, personalLink, answer(student, confirmed));
    }

    private static String answer(String student, boolean confirmed) {
        return "{\"student\": %s, \"confirmed\": %s}".formatted(student, confirmed);
    }

    private MvcTestResult send(HttpMethod method, String personalLink, String json) {
        return mvc.method(method).uri(ANSWER_PATH).header(ANSWER_TOKEN, personalLink)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }
}
