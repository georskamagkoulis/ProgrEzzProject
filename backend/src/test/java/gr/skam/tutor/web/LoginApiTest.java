package gr.skam.tutor.web;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static gr.skam.tutor.web.LoginSteps.EMAIL;
import static gr.skam.tutor.web.LoginSteps.OTHER_EMAIL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

/** Signing in over HTTP with a code from the email, on committed data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class LoginApiTest {

    private final LoginSteps api;
    private final CodeInbox inbox;
    private final MovableClock clock;
    private final JdbcClient jdbc;

    LoginApiTest(LoginSteps api, CodeInbox inbox, MovableClock clock, JdbcClient jdbc) {
        this.api = api;
        this.inbox = inbox;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    @BeforeEach
    void registerTeachers() {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        api.registerTeachers();
    }

    @AfterEach
    void deleteTeachers() {
        api.deleteTeachers();
    }

    @Test
    void theCodeFromTheEmailOpensTheTeachersOwnAccount() throws Exception {
        String mine = api.signIn(EMAIL);
        String others = api.signIn(OTHER_EMAIL);

        assertThat(api.me(mine)).bodyJson().extractingPath("$.email").isEqualTo(EMAIL);
        assertThat(api.me(others)).bodyJson().extractingPath("$.email").isEqualTo(OTHER_EMAIL);
    }

    @Test
    void theEmailMayBeTypedInCapitalsAndWithSpaces() throws Exception {
        assertThat(api.requestCode("  LOGIN-API@Example.GR ")).hasStatus(HttpStatus.ACCEPTED);

        assertThat(api.login("Login-Api@example.gr ", inbox.next(EMAIL))).hasStatus(HttpStatus.OK);
    }

    @Test
    void aCodeWorksOnlyOnce() throws Exception {
        String code = api.receiveCode(EMAIL);
        assertThat(api.login(EMAIL, code)).hasStatus(HttpStatus.OK);

        assertThat(api.login(EMAIL, code)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** Without the lock of the teacher's row, several of these could open a session. */
    @Test
    void aCodeSentByFourDevicesAtOnceOpensOneSession() throws Exception {
        String code = api.receiveCode(EMAIL);
        List<Callable<Integer>> attempts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            attempts.add(() -> api.login(EMAIL, code).getResponse().getStatus());
        }

        assertThat(inParallel(attempts)).containsExactlyInAnyOrder(200, 401, 401, 401);
    }

    /** Without the lock, each of these could find that no code was sent yet. */
    @Test
    void fourRequestsAtOnceSendOneCode() throws Exception {
        List<Callable<Integer>> requests = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            requests.add(() -> api.requestCode(EMAIL).getResponse().getStatus());
        }

        assertThat(inParallel(requests)).containsOnly(202);
        assertThat(api.storedCodes()).isEqualTo(1);
        assertThat(api.login(EMAIL, inbox.next(EMAIL))).hasStatus(HttpStatus.OK);
    }

    private static List<Integer> inParallel(List<Callable<Integer>> calls)
            throws InterruptedException, ExecutionException {
        try (ExecutorService threads = Executors.newFixedThreadPool(calls.size())) {
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> result : threads.invokeAll(calls)) {
                results.add(result.get());
            }
            return results;
        }
    }

    @Test
    void aCodeExpiresAfterTenMinutes() throws Exception {
        String code = api.receiveCode(EMAIL);
        clock.advance(Duration.ofMinutes(10));

        assertThat(api.login(EMAIL, code)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** Proves that wrong tries are committed although the answer is a refusal. */
    @Test
    void afterFiveWrongTriesTheRightCodeIsRefusedToo() throws Exception {
        String code = api.receiveCode(EMAIL);
        for (int i = 0; i < 5; i++) {
            assertThat(api.login(EMAIL, LoginSteps.wrong(code))).hasStatus(HttpStatus.UNAUTHORIZED);
        }

        assertThat(api.login(EMAIL, code)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void theFifthTryStillCounts() throws Exception {
        String code = api.receiveCode(EMAIL);
        for (int i = 0; i < 4; i++) {
            api.login(EMAIL, LoginSteps.wrong(code));
        }

        assertThat(api.login(EMAIL, code)).hasStatus(HttpStatus.OK);
    }

    @Test
    void aTeachersCodeDoesNotOpenAnotherTeachersAccount() throws Exception {
        String code = api.receiveCode(EMAIL);

        assertThat(api.login(OTHER_EMAIL, code)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void anAddressWithoutAnAccountGetsTheSameAnswers() {
        MvcTestResult unknown = api.requestCode("login-api-nobody@example.gr");

        assertThat(unknown).hasStatus(HttpStatus.ACCEPTED);
        assertThat(unknown).bodyText().isEmpty();
        assertThat(api.login("login-api-nobody@example.gr", "123456"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aSecondCodeWithinAMinuteIsNotSentAndTheFirstStillWorks() throws Exception {
        String code = api.receiveCode(EMAIL);
        clock.advance(Duration.ofSeconds(59));

        assertThat(api.requestCode(EMAIL)).hasStatus(HttpStatus.ACCEPTED);
        assertThat(api.storedCodes()).isEqualTo(1);
        assertThat(api.login(EMAIL, code)).hasStatus(HttpStatus.OK);
    }

    @Test
    void aNewCodeReplacesTheOneBefore() throws Exception {
        String first = api.receiveCode(EMAIL);
        clock.advance(Duration.ofMinutes(1));
        String second = api.receiveCode(EMAIL);

        // Two random codes are equal once in a million; then there is nothing to check.
        assumeThat(first).isNotEqualTo(second);
        assertThat(api.login(EMAIL, first)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(api.login(EMAIL, second)).hasStatus(HttpStatus.OK);
    }

    @Test
    void atMostTenCodesAreSentInTwentyFourHours() throws Exception {
        for (int i = 0; i < 10; i++) {
            api.receiveCode(EMAIL);
            clock.advance(Duration.ofMinutes(1));
        }
        api.requestCode(EMAIL);
        assertThat(api.storedCodes()).isEqualTo(10);

        clock.advance(Duration.ofHours(24));
        api.receiveCode(EMAIL);
        assertThat(api.storedCodes()).isEqualTo(1);
    }

    @Test
    void theDatabaseHoldsNeitherTheCodeNorTheToken() throws Exception {
        String code = api.receiveCode(EMAIL);
        assertThat(jdbc.sql("select code_hash from login_code").query(String.class).list())
                .isNotEmpty().doesNotContain(code);

        String token = JsonPath.read(
                api.login(EMAIL, code).getResponse().getContentAsString(), "$.token");
        assertThat(jdbc.sql("select token_hash from teacher_session").query(String.class).list())
                .isNotEmpty().doesNotContain(token);
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "1234567", "12a456", "١٢٣٤٥٦"})
    void aCodeThatIsNotSixDigitsIsABadRequest(String code) {
        assertThat(api.login(EMAIL, code)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"email\": \"not-an-email\"}", "not json"})
    void aRequestWithoutAnEmailIsABadRequest(String json) {
        assertThat(api.post("/api/login/code", json)).hasStatus(HttpStatus.BAD_REQUEST);
    }
}
