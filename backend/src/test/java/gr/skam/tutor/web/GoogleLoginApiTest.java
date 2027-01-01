package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jwt.JWTClaimsSet;
import gr.skam.tutor.service.GoogleStub;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static gr.skam.tutor.web.LoginSteps.EMAIL;
import static gr.skam.tutor.web.LoginSteps.OTHER_EMAIL;
import static org.assertj.core.api.Assertions.assertThat;

/** Signing in over HTTP with a Google account, on committed data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class GoogleLoginApiTest {

    private static final GoogleStub GOOGLE = new GoogleStub();
    private static final String PATH = "/api/login/google";
    private static final String MARIAS = "google-marias";
    private static final String STRANGERS = "google-strangers";

    private final LoginSteps api;
    private final MovableClock clock;
    private final JdbcClient jdbc;

    GoogleLoginApiTest(LoginSteps api, MovableClock clock, JdbcClient jdbc) {
        this.api = api;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    @DynamicPropertySource
    static void ourGoogle(DynamicPropertyRegistry properties) {
        properties.add("tutor.google.keys-url", GOOGLE::keysUrl);
        // As many as there are kinds of app, with a comma between them.
        properties.add("tutor.google.client-ids", () -> "another-id," + GoogleStub.CLIENT_ID);
    }

    @BeforeEach
    void registerTeachers() {
        deleteTeachers();
        api.registerTeachers();
    }

    @AfterEach
    void deleteTeachers() {
        api.deleteTeachers();
    }

    private JWTClaimsSet.Builder claims(String sub, String email) {
        return GoogleStub.claims(sub, email, Instant.now(clock));
    }

    private MvcTestResult signIn(JWTClaimsSet.Builder claims) {
        return send(GOOGLE.sign(claims));
    }

    private MvcTestResult send(String idToken) {
        return api.post(PATH, "{\"idToken\": \"%s\"}".formatted(idToken));
    }

    private void assertSignsIn(JWTClaimsSet.Builder claims, String email)
            throws UnsupportedEncodingException {
        MvcTestResult result = signIn(claims);
        assertThat(result).hasStatus(HttpStatus.OK);
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.token");
        assertThat(api.me(token)).bodyJson().extractingPath("$.email").isEqualTo(email);
    }

    @Test
    void aGoogleAccountOpensTheAccountOfTheTeacherWithItsEmail() throws Exception {
        assertSignsIn(claims(MARIAS, "Login-API@example.gr"), EMAIL);
        assertSignsIn(claims("google-others", OTHER_EMAIL), OTHER_EMAIL);
    }

    @Test
    void afterTheFirstTimeTheAccountCountsAndNotItsEmail() throws Exception {
        assertSignsIn(claims(MARIAS, EMAIL), EMAIL);

        // Even the address of another teacher.
        assertSignsIn(claims(MARIAS, OTHER_EMAIL), EMAIL);
        assertSignsIn(claims(MARIAS, EMAIL).claim("email_verified", false), EMAIL);
    }

    /** An organisation may give the address of someone who left to someone new. */
    @Test
    void anotherAccountWithTheSameEmailDoesNotGetIn() throws Exception {
        assertSignsIn(claims(MARIAS, EMAIL), EMAIL);

        assertThat(signIn(claims(STRANGERS, EMAIL))).hasStatus(HttpStatus.UNAUTHORIZED);
        assertSignsIn(claims(MARIAS, EMAIL), EMAIL);
    }

    @Test
    void anAddressThatGoogleDoesNotAnswerForDoesNotGetIn() {
        assertThat(signIn(claims(STRANGERS, EMAIL).claim("hd", null)))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(linkedAccounts()).isZero();
    }

    @Test
    void nobodyGetsAnAccountBySigningIn() {
        String nobody = "google-nobody@example.gr";

        assertThat(signIn(claims(STRANGERS, nobody))).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(jdbc.sql("select count(*) from teacher where email = :email")
                .param("email", nobody).query(Integer.class).single()).isZero();
    }

    @Test
    void aFalseProofOpensAndLinksNothing() {
        MvcTestResult refused = send(GOOGLE.forge(claims(STRANGERS, EMAIL)));

        assertThat(refused).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(refused).bodyText().isEmpty();
        assertThat(linkedAccounts()).isZero();
    }

    /** Without the lock, both could find that the teacher has no Google account yet. */
    @Test
    void twoAccountsAtOnceLinkOnlyOne() throws Exception {
        String marias = GOOGLE.sign(claims(MARIAS, EMAIL));
        String strangers = GOOGLE.sign(claims(STRANGERS, EMAIL));

        assertThat(AtOnce.run(List.of(
                () -> send(marias).getResponse().getStatus(),
                () -> send(strangers).getResponse().getStatus())))
                .containsExactlyInAnyOrder(200, 401);
    }

    @Test
    void theSameAccountFromFourPhonesAtOnceGetsInOnAll() throws Exception {
        String proof = GOOGLE.sign(claims(MARIAS, EMAIL));

        assertThat(AtOnce.run(Collections.nCopies(4,
                () -> send(proof).getResponse().getStatus()))).containsOnly(200);
    }

    @Test
    void aCodeStillWorksForTheSameTeacher() throws Exception {
        assertSignsIn(claims(MARIAS, EMAIL), EMAIL);

        assertThat(api.me(api.signIn(EMAIL))).hasStatus(HttpStatus.OK);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"idToken\": \" \"}", "not json"})
    void aRequestWithoutAProofIsABadRequest(String json) {
        assertThat(api.post(PATH, json)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    private int linkedAccounts() {
        return jdbc.sql("select count(*) from teacher where google_sub is not null")
                .query(Integer.class).single();
    }
}
