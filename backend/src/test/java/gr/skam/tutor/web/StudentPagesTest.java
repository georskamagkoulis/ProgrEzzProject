package gr.skam.tutor.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.exception.ProblemCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** That the pages of the student form open without an account, and nothing else does. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class StudentPagesTest {

    private final MockMvcTester mvc;

    StudentPagesTest(MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @ParameterizedTest
    @ValueSource(strings = {"/form", "/answer"})
    void bothLinksOpenThePage(String path) {
        MvcTestResult page = mvc.get().uri(path).exchange();

        assertThat(page).hasStatus(HttpStatus.OK);
        assertThat(page).hasForwardedUrl("/student-form/index.html");
        assertThat(page).hasHeader("Referrer-Policy", "no-referrer");
        assertThat(page).headers().hasHeaderSatisfying("Content-Security-Policy",
                policy -> assertThat(policy).singleElement().asString()
                        .contains("default-src 'none'", "script-src 'self'")
                        .doesNotContain("unsafe"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"index.html", "form.css", "form.js", "hours.js", "texts.js",
            "icon.svg"})
    void thePagesFilesAreServed(String file) {
        assertThat(mvc.get().uri("/student-form/" + file)).hasStatus(HttpStatus.OK);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/index.html", "/student-form", "/student-form/a/b",
            "/application.properties"})
    void nothingElseOpens(String path) {
        assertThat(mvc.get().uri(path)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void thePageOffersEveryGradeAndWayOfTeaching() throws IOException {
        assertThat(texts())
                .contains(Arrays.stream(Grade.values()).map(grade -> grade + ":").toList())
                .contains(Arrays.stream(GroupPreference.values()).map(way -> way + ":").toList());
    }

    private static String texts() throws IOException {
        return new ClassPathResource("static/student-form/texts.js")
                .getContentAsString(StandardCharsets.UTF_8);
    }

    /** The general words would blame the student's connection, or say that something broke. */
    @Test
    void thePageHasWordsForAFormThatTakesNoMoreAnswers() throws IOException {
        assertThat(texts()).contains("\"" + ErrorCode.FORM_FULL + "\"",
                "\"" + ErrorCode.FORM_BUSY + "\"");
    }

    /** Without its own words, the page could only say that something is wrong. */
    @Test
    void thePageHasWordsForEveryProblem() throws IOException {
        String texts = texts();

        assertThat(Arrays.stream(ProblemCode.values()).map(ProblemCode::name)
                .filter(code -> !texts.contains(code + ":")))
                // About what only a teacher enters.
                .containsExactlyInAnyOrder("MAKEUP_OVERLAPS_WORK", "MAKEUP_OVERLAPS_BLOCKED",
                        "NOT_CONSECUTIVE_FROM_ONE", "SAME_REGION", "ALREADY_BEGUN",
                        "ALREADY_CANCELLED");
    }
}
