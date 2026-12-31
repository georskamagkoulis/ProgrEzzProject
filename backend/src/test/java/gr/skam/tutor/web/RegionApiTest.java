package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;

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

import static org.assertj.core.api.Assertions.assertThat;

/** A new teacher in Lamia, who starts without any region, over HTTP and on committed data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class RegionApiTest {

    private static final String REGIONS = "/api/regions";
    private static final String STAVROS = "Σταυρός";
    private static final String ANNA = "anna@example.gr";
    private static final String CODE = "$.code";
    private static final String FIRST_PROBLEM = "$.problems[0].code";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final JdbcClient jdbc;
    private final FormApi forms;

    private TeacherApi maria;
    private TeacherApi nikos;

    RegionApiTest(MockMvcTester mvc, LoginSteps logins, JdbcClient jdbc) {
        this.mvc = mvc;
        this.logins = logins;
        this.jdbc = jdbc;
        this.forms = new FormApi(mvc, logins);
    }

    @BeforeEach
    void signInANewTeacherAndAnother() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        logins.deleteTeachers();
        logins.registerTeachers();
        jdbc.sql("""
                delete from teacher_region
                where teacher_id = (select id from teacher where email = :email)
                """).param("email", LoginSteps.EMAIL).update();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    private static MvcTestResult add(TeacherApi teacher, String name) {
        return teacher.post(REGIONS, "{\"name\": \"%s\"}".formatted(name));
    }

    private static int added(TeacherApi teacher, String name)
            throws UnsupportedEncodingException {
        MvcTestResult result = add(teacher, name);
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private static void assertUnknownRegion(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath(FIRST_PROBLEM).isEqualTo("UNKNOWN_REGION");
    }

    @Test
    void theFormOpensOnceThereIsARegionAndShowsOnlyThoseOfTheTeacher() throws Exception {
        maria.saveWeek();
        assertThat(maria.get("/api/readiness")).bodyJson()
                .extractingPath("$.regionsMissing").isEqualTo(true);
        assertThat(maria.put(FormApi.FORM_LINK, "{\"open\": true}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.problems[0].field").isEqualTo("regions");

        added(maria, STAVROS);
        String link = FormApi.open(maria);

        assertThat(forms.form(link)).bodyJson().extractingPath("$.regions[*].name").asArray()
                .containsExactly(STAVROS);
        String anna = maria.student(ANNA, maria.addSubject("Μαθηματικά"));
        assertThat(forms.submit(link, anna, true)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(TeacherApi.STUDENTS)).bodyJson()
                .extractingPath("$[0].region").isEqualTo(STAVROS);
        assertThat(maria.get("/api/readiness")).bodyJson()
                .extractingPath("$.regionsMissing").isEqualTo(false);
    }

    @Test
    void aRegionOfAnotherTeacherIsUnknownEverywhere() throws Exception {
        int stavros = added(maria, STAVROS);
        nikos.saveWeek();
        long subject = nikos.addSubject("Φυσική");
        String student = nikos.student(ANNA, subject)
                .replaceFirst("\"regionId\": \\d+", "\"regionId\": " + stavros);
        int own = JsonPath.read(nikos.get(REGIONS).getResponse().getContentAsString(), "$[0].id");

        assertThat(nikos.get(REGIONS)).bodyText().doesNotContain(STAVROS);
        assertThat(nikos.get(REGIONS + "/ready")).bodyText().doesNotContain(STAVROS);
        assertUnknownRegion(nikos.post(TeacherApi.STUDENTS, student));
        assertUnknownRegion(forms.submit(FormApi.open(nikos), student, true));
        assertUnknownRegion(nikos.put("/api/travel-times", """
                {"travelTimes": [{"regionId": %d, "otherRegionId": %d, "minutes": 20}]}
                """.formatted(own, stavros)));
        assertUnknownRegion(nikos.put(TeacherApi.WEEK, """
                {"work": [{"day": "TUESDAY", "start": "16:00", "end": "20:00"}],
                 "blocked": [{"day": "TUESDAY", "start": "16:00", "end": "17:00"}],
                 "makeup": [], "schoolRegionId": %d}
                """.formatted(stavros)));
        assertThat(nikos.put(REGIONS + "/" + stavros, "{\"name\": \"Άλλο\"}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(nikos.delete(REGIONS + "/" + stavros)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void aRegionInUseSaysWhoLivesThereAndIsRemovedAfterwards() throws Exception {
        int stavros = added(maria, STAVROS);
        maria.saveWeek();
        long anna = maria.addStudent(ANNA, maria.addSubject("Μαθηματικά"));
        String path = REGIONS + "/" + stavros;

        MvcTestResult refused = maria.delete(path);
        assertThat(refused).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath(CODE).isEqualTo("REGION_IN_USE");
        assertThat(refused).bodyJson().extractingPath("$.students").asArray()
                .containsExactly("Άννα");

        assertThat(maria.put(path, "{\"name\": \"Σταυρός Λαμίας\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(TeacherApi.STUDENTS)).bodyJson()
                .extractingPath("$[0].region").isEqualTo("Σταυρός Λαμίας");

        assertThat(maria.delete(TeacherApi.STUDENTS + "/" + anna))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.delete(path)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(REGIONS)).bodyJson().extractingPath("$").asArray().isEmpty();
    }

    @Test
    void aNameLikeAnAddressOrAlreadyThereIsRefused() throws Exception {
        added(maria, STAVROS);

        assertThat(add(maria, "Όθωνος 12")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath(FIRST_PROBLEM).isEqualTo("INVALID");
        assertThat(add(maria, "ΣΤΑΥΡΟΣ")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath(FIRST_PROBLEM).isEqualTo("DUPLICATE");
        assertThat(mvc.get().uri(REGIONS)).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
