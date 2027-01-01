package gr.skam.tutor.web;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** What anyone can send without signing in, and how much of it. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class RequestLimitsApiTest {

    private static final String LOGIN = "/api/login";
    private static final String CODE = "/api/login/code";
    private static final String GOOGLE = "/api/login/google";
    private static final String FALSE_PROOF = "{\"idToken\": \"false\"}";
    private static final String NOBODY = "{\"email\": \"limits-nobody@example.gr\"}";
    private static final String NOBODY_LOGS_IN =
            "{\"requestId\": \"unknown\", \"code\": \"12345678\"}";

    private final MockMvcTester mvc;
    private final MovableClock clock;

    RequestLimitsApiTest(MockMvcTester mvc, MovableClock clock) {
        this.mvc = mvc;
        this.clock = clock;
    }

    private MvcTestResult post(String address, String path, String json) {
        return mvc.post().uri(path).remoteAddress(address)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    /** An address reserved for examples. */
    private static String ipv4(int host) {
        return "192.0.2.%d".formatted(host);
    }

    private static String ipv6(int network, int host) {
        return "2001:db8:0:%d:0:0:0:%x".formatted(network, host);
    }

    private static void assertRefused(MvcTestResult result, HttpStatus status, ErrorCode code) {
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code.name());
    }

    @Test
    void anAddressAsksForTenCodesADayAndAnotherIsNotAffected() {
        for (int i = 0; i < 10; i++) {
            assertThat(post(ipv4(1), CODE, NOBODY)).hasStatus(HttpStatus.OK);
        }

        MvcTestResult eleventh = post(ipv4(1), CODE, NOBODY);
        assertRefused(eleventh, HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS);
        assertThat(eleventh).hasHeader(HttpHeaders.RETRY_AFTER, "86401");
        assertThat(post(ipv4(2), CODE, NOBODY)).hasStatus(HttpStatus.OK);
        assertThat(post(ipv4(1), LOGIN, NOBODY_LOGS_IN))
                .hasStatus(HttpStatus.UNAUTHORIZED);

        clock.advance(Duration.ofHours(24));
        assertThat(post(ipv4(1), CODE, NOBODY)).hasStatus(HttpStatus.OK);
    }

    @Test
    void anAddressSendsThirtyGoogleProofsAnHour() {
        for (int i = 0; i < 30; i++) {
            assertThat(post(ipv4(7), GOOGLE, FALSE_PROOF)).hasStatus(HttpStatus.UNAUTHORIZED);
        }

        assertRefused(post(ipv4(7), GOOGLE, FALSE_PROOF),
                HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS);
        assertThat(post(ipv4(8), GOOGLE, FALSE_PROOF)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** Whoever has an IPv6 network could otherwise use a new address for every request. */
    @Test
    void theAddressesOfAnIpv6NetworkCountTogether() {
        for (int i = 0; i < 30; i++) {
            post(ipv6(1, i), LOGIN, NOBODY_LOGS_IN);
        }

        assertRefused(post(ipv6(1, 30), LOGIN, NOBODY_LOGS_IN),
                HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS);
        assertThat(post(ipv6(2, 1), LOGIN, NOBODY_LOGS_IN))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /**
     * A customer may have a site of many IPv6 networks: together they get ten times the limit,
     * so new networks cannot be used without end. Another site is not affected.
     */
    @Test
    void theNetworksOfAnIpv6SiteCountTogetherWithAHigherLimit() {
        for (int network = 0; network < 600; network++) {
            post(siteNetwork(1, network), "/api/form/guess", "{}");
        }

        assertRefused(post(siteNetwork(1, 600), "/api/form/guess", "{}"),
                HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS);
        assertThat(post(siteNetwork(2, 0), "/api/form/guess", "{}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    /** Otherwise one stranger could use up the thirty codes that a teacher may be sent a day. */
    @Test
    void theNetworksOfAnIpv6SiteShareTenCodesADay() {
        for (int network = 0; network < 10; network++) {
            assertThat(post(siteNetwork(3, network), CODE, NOBODY)).hasStatus(HttpStatus.OK);
        }

        assertRefused(post(siteNetwork(3, 10), CODE, NOBODY),
                HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS);
        assertThat(post(siteNetwork(4, 0), CODE, NOBODY)).hasStatus(HttpStatus.OK);
    }

    private static String siteNetwork(int site, int network) {
        return "2001:db8:%x:%x::1".formatted(site + 0x100, network);
    }

    /** The same phone, however its address is written. */
    @Test
    void anIpv4AddressWrittenAsIpv6CountsAsItself() {
        for (int i = 0; i < 30; i++) {
            post("::ffff:" + ipv4(5), LOGIN, NOBODY_LOGS_IN);
        }

        assertThat(post(ipv4(5), LOGIN, NOBODY_LOGS_IN))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(post("::ffff:" + ipv4(6), LOGIN, NOBODY_LOGS_IN))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void submittedAnswersAreLimitedWhateverTheLink() {
        for (int i = 0; i < 60; i++) {
            post(ipv4(3), "/api/form/guess" + i, "{}");
        }

        assertRefused(post(ipv4(3), "/api/form/another", "{}"),
                HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS);
    }

    @Test
    void confirmationsAreLimitedWhateverTheLink() {
        String path = "/api/answer/email-confirmation";
        for (int i = 0; i < 60; i++) {
            post(ipv4(7), path, "{}");
        }

        assertRefused(post(ipv4(7), path, "{}"), HttpStatus.TOO_MANY_REQUESTS,
                ErrorCode.TOO_MANY_REQUESTS);
    }

    @Test
    void aRequestLargerThanAnyRealOneIsRefused() {
        assertRefused(post(ipv4(4), LOGIN, " ".repeat(64 * 1024 + 1)),
                HttpStatus.CONTENT_TOO_LARGE, ErrorCode.TOO_LARGE);
    }

    @Test
    void aRequestThatDoesNotSayItsSizeIsRefused() {
        assertRefused(mvc.post().uri(LOGIN).header(HttpHeaders.TRANSFER_ENCODING, "chunked")
                .exchange(), HttpStatus.LENGTH_REQUIRED, ErrorCode.BAD_REQUEST);
    }
}
