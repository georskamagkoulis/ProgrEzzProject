package gr.skam.tutor.web;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static gr.skam.tutor.web.LoginSteps.EMAIL;
import static org.assertj.core.api.Assertions.assertThat;

/** What a signed-in device can do, for how long, and what stays closed without one. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LoginTestConfig.class)
class SessionApiTest {

    private final MockMvcTester mvc;
    private final LoginSteps api;
    private final MovableClock clock;

    SessionApiTest(MockMvcTester mvc, LoginSteps api, MovableClock clock) {
        this.mvc = mvc;
        this.api = api;
        this.clock = clock;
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
    void signingOutStopsOnlyThisDevice() throws Exception {
        String phone = api.signIn(EMAIL);
        clock.advance(Duration.ofMinutes(1));
        String tablet = api.signIn(EMAIL);

        assertThat(mvc.post().uri("/api/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + phone).exchange())
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(api.me(phone)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(api.me(tablet)).hasStatus(HttpStatus.OK);
    }

    /** After a lost phone: no device stays signed in, and no other teacher is touched. */
    @Test
    void signingOutEverywhereStopsEveryDeviceOfTheTeacherOnly() throws Exception {
        String phone = api.signIn(EMAIL);
        clock.advance(Duration.ofMinutes(1));
        String tablet = api.signIn(EMAIL);
        String other = api.signIn(LoginSteps.OTHER_EMAIL);

        assertThat(mvc.post().uri("/api/logout/everywhere")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tablet).exchange())
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(api.me(phone)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(api.me(tablet)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(api.me(other)).hasStatus(HttpStatus.OK);
    }

    @Test
    void aSessionLastsSixtyDaysFromItsLastUse() throws Exception {
        String token = api.signIn(EMAIL);
        clock.advance(Duration.ofDays(59));
        assertThat(api.me(token)).hasStatus(HttpStatus.OK);
        clock.advance(Duration.ofDays(59));
        assertThat(api.me(token)).hasStatus(HttpStatus.OK);

        clock.advance(Duration.ofDays(60));
        assertThat(api.me(token)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "nonsense", "0000000000000000000000000000000000000000000"})
    void anUnknownTokenIsRefused(String token) {
        assertThat(api.me(token)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/me", "/api/not-made-yet", "/h2-console", "/actuator/env"})
    void nothingElseIsOpenWithoutSigningIn(String path) {
        assertThat(mvc.get().uri(path).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aPathOutsideTheApiIsClosedToTeachersToo() throws Exception {
        assertThat(mvc.get().uri("/actuator/env")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + api.signIn(EMAIL)).exchange())
                .hasStatus(HttpStatus.FORBIDDEN);
    }
}
