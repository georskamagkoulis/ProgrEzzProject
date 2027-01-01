package gr.skam.tutor.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

/** The teacher's wishes over HTTP, on committed data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class WishApiTest {

    private static final String WISHES = "/api/wishes";
    private static final String REGIONS = "/api/regions";

    private final MockMvcTester mvc;
    private final LoginSteps logins;

    private TeacherApi maria;
    private TeacherApi nikos;

    WishApiTest(MockMvcTester mvc, LoginSteps logins) {
        this.mvc = mvc;
        this.logins = logins;
    }

    @BeforeEach
    void signInTwoTeachers() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        logins.deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        nikos = new TeacherApi(mvc, logins.signIn(LoginSteps.OTHER_EMAIL));
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    private static String wishAbout(int regionId) {
        return """
                {"regions": [{"regionId": %d, "rule": "ONLY_ON", "days": ["TUESDAY"]}],
                 "days": [{"day": "FRIDAY", "atMost": 2}]}
                """.formatted(regionId);
    }

    @Test
    void theWishesComeBackAsTheyWereSentToTheirTeacherOnly() throws Exception {
        int region = JsonPath.read(
                maria.get(REGIONS).getResponse().getContentAsString(), "$[0].id");

        assertThat(maria.put(WISHES, wishAbout(region))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(maria.get(WISHES)).hasStatusOk().bodyJson()
                .isStrictlyEqualTo(wishAbout(region));
        assertThat(nikos.get(WISHES)).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"regions\": [], \"days\": []}");
        // Left for the cleanup: a teacher is deleted together with a wish about a region.
        assertThat(nikos.put(WISHES, wishAbout(region))).hasStatus(HttpStatus.NO_CONTENT);
        // The region goes, and its wish with it, on committed data.
        assertThat(maria.delete(REGIONS + "/" + region)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(WISHES)).bodyJson().isStrictlyEqualTo(
                "{\"regions\": [], \"days\": [{\"day\": \"FRIDAY\", \"atMost\": 2}]}");
    }

    @Test
    void aRegionOfAnotherTeacherIsUnknown() throws Exception {
        int stavros = JsonPath.read(maria.post(REGIONS, "{\"name\": \"Σταυρός\"}")
                .getResponse().getContentAsString(), "$.id");

        assertThat(nikos.put(WISHES, wishAbout(stavros))).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.problems[0].code").isEqualTo("UNKNOWN_REGION");
    }

    @Test
    void aMissingListOrAnUnknownRuleIsRefusedAndNobodyReadsThemSignedOut() {
        assertThat(maria.put(WISHES, "{\"days\": []}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(maria.put(WISHES, wishAbout(1).replace("ONLY_ON", "MAYBE")))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri(WISHES)).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
