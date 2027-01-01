package gr.skam.tutor.web;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import com.jayway.jsonpath.JsonPath;
import gr.skam.tutor.web.LoginSteps.Received;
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
import static gr.skam.tutor.web.LoginSteps.Received.requestIdOf;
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

    /** Another code than this one. */
    private static String wrong(String code) {
        return "%08d".formatted((Integer.parseInt(code) + 1) % 100_000_000);
    }

    private int storedCodes() {
        return jdbc.sql("""
                select count(*) from login_code c join teacher t on t.id = c.teacher_id
                where t.email = :email
                """).param("email", EMAIL).query(Integer.class).single();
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
        String requestId = requestIdOf(api.requestCode("  LOGIN-API@Example.GR "));

        assertThat(api.login(requestId, inbox.next(EMAIL))).hasStatus(HttpStatus.OK);
    }

    @Test
    void aCodeWorksOnlyOnce() throws Exception {
        Received mine = api.receiveCode(EMAIL);
        assertThat(api.login(mine)).hasStatus(HttpStatus.OK);

        assertThat(api.login(mine)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** Without the lock of the teacher's row, several of these could open a session. */
    @Test
    void aCodeSentByFourDevicesAtOnceOpensOneSession() throws Exception {
        Received mine = api.receiveCode(EMAIL);

        assertThat(AtOnce.run(fourTimes(() -> api.login(mine))))
                .containsExactlyInAnyOrder(200, 401, 401, 401);
    }

    private static List<Callable<Integer>> fourTimes(Supplier<MvcTestResult> request) {
        return Collections.nCopies(4, () -> request.get().getResponse().getStatus());
    }

    @Test
    void aCodeExpiresAfterTenMinutes() throws Exception {
        Received mine = api.receiveCode(EMAIL);
        clock.advance(Duration.ofMinutes(10));

        assertThat(api.login(mine)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** Proves that wrong tries are committed although the answer is a refusal. */
    @Test
    void afterFiveWrongTriesTheRightCodeIsRefusedToo() throws Exception {
        Received mine = api.receiveCode(EMAIL);
        for (int i = 0; i < 5; i++) {
            assertThat(api.login(mine.requestId(), wrong(mine.code())))
                    .hasStatus(HttpStatus.UNAUTHORIZED);
        }

        assertThat(api.login(mine)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** If the tries were read before the lock, some of these four would not be counted. */
    @Test
    void wrongTriesSentAtOnceAllCount() throws Exception {
        Received mine = api.receiveCode(EMAIL);
        String wrong = wrong(mine.code());

        assertThat(AtOnce.run(fourTimes(() -> api.login(mine.requestId(), wrong))))
                .containsOnly(401);
        api.login(mine.requestId(), wrong);

        assertThat(api.login(mine)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void theFifthTryStillCounts() throws Exception {
        Received mine = api.receiveCode(EMAIL);
        for (int i = 0; i < 4; i++) {
            api.login(mine.requestId(), wrong(mine.code()));
        }

        assertThat(api.login(mine)).hasStatus(HttpStatus.OK);
    }

    /** Whoever knows the email can ask for codes too, but not touch the teacher's own. */
    @Test
    void aStrangersWrongTriesDoNotUseUpTheTeachersCode() throws Exception {
        Received mine = api.receiveCode(EMAIL);
        Received strangers = api.receiveCode(EMAIL);
        for (int i = 0; i < 6; i++) {
            assertThat(api.login(strangers.requestId(), wrong(strangers.code())))
                    .hasStatus(HttpStatus.UNAUTHORIZED);
        }

        assertThat(api.login(mine)).hasStatus(HttpStatus.OK);
    }

    @Test
    void aStrangerWhoAskedAMomentEarlierDoesNotStopTheTeachersCode() throws Exception {
        api.receiveCode(EMAIL);

        assertThat(api.login(api.receiveCode(EMAIL))).hasStatus(HttpStatus.OK);
    }

    @Test
    void aCodeWorksOnlyForTheRequestThatAskedForIt() throws Exception {
        Received mine = api.receiveCode(EMAIL);
        Received strangers = api.receiveCode(EMAIL);

        // Two random codes are equal once in a hundred million; then there is nothing to check.
        assumeThat(mine.code()).isNotEqualTo(strangers.code());
        assertThat(api.login(strangers.requestId(), mine.code()))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(api.login("unknown", mine.code())).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(api.login(mine)).hasStatus(HttpStatus.OK);
    }

    @Test
    void signingInEndsTheOtherCodesOfTheTeacherAndOnlyTheirs() throws Exception {
        Received earlier = api.receiveCode(EMAIL);
        Received others = api.receiveCode(OTHER_EMAIL);
        assertThat(api.login(api.receiveCode(EMAIL))).hasStatus(HttpStatus.OK);

        assertThat(api.login(earlier)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(api.login(others)).hasStatus(HttpStatus.OK);
    }

    @Test
    void anAddressWithoutAnAccountGetsTheSameAnswers() throws Exception {
        String known = api.receiveCode(EMAIL).requestId();
        MvcTestResult answer = api.requestCode("login-api-nobody@example.gr");
        String unknown = requestIdOf(answer);

        assertThat(answer).bodyJson().extractingPath("$").asMap().containsOnlyKeys("requestId");
        assertThat(unknown).hasSameSizeAs(known).isNotEqualTo(known);
        assertThat(api.login(unknown, "12345678")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** The last one is asked for by four at once: without the lock, each could find room. */
    @Test
    void atMostThirtyCodesAreSentInTwentyFourHours() throws Exception {
        for (int i = 0; i < 29; i++) {
            api.receiveCode(EMAIL);
        }
        assertThat(AtOnce.run(fourTimes(() -> api.requestCode(EMAIL)))).containsOnly(200);
        inbox.next(EMAIL);
        assertThat(storedCodes()).isEqualTo(30);

        clock.advance(Duration.ofHours(24).plusSeconds(1));
        api.receiveCode(EMAIL);
        assertThat(storedCodes()).isEqualTo(1);
    }

    @Test
    void theDatabaseHoldsNoneOfTheSecrets() throws Exception {
        Received mine = api.receiveCode(EMAIL);
        assertThat(jdbc.sql("select code_hash from login_code").query(String.class).list())
                .isNotEmpty().doesNotContain(mine.code());
        assertThat(jdbc.sql("select request_hash from login_code").query(String.class).list())
                .isNotEmpty().doesNotContain(mine.requestId());

        String token = JsonPath.read(
                api.login(mine).getResponse().getContentAsString(), "$.token");
        assertThat(jdbc.sql("select token_hash from teacher_session").query(String.class).list())
                .isNotEmpty().doesNotContain(token);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234567", "123456789", "12a45678", "١٢٣٤٥٦٧٨"})
    void aCodeThatIsNotEightDigitsIsABadRequest(String code) {
        assertThat(api.login("any-request", code)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"email\": \"not-an-email\"}", "not json"})
    void aRequestWithoutAnEmailIsABadRequest(String json) {
        assertThat(api.post("/api/login/code", json)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"code\": \"12345678\"}",
        "{\"requestId\": \" \", \"code\": \"12345678\"}"})
    void aLoginWithoutARequestIsABadRequest(String json) {
        assertThat(api.post("/api/login", json)).hasStatus(HttpStatus.BAD_REQUEST);
    }
}
