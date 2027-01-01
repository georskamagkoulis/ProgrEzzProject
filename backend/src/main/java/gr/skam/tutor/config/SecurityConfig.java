package gr.skam.tutor.config;

import java.time.Clock;

import gr.skam.tutor.service.SessionService;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

/**
 * Who may call what. Closed unless opened here: a new endpoint under {@code /api} needs a
 * signed-in teacher, and any other new path is refused, until a line below says otherwise.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    // The form's page runs only its own files and talks only to this server, so a name with
    // HTML in it could do nothing even if the page showed it as HTML.
    private static final String PAGE_POLICY = "default-src 'none'; script-src 'self'; "
            + "style-src 'self'; connect-src 'self'; img-src 'self'; base-uri 'none'; "
            + "form-action 'none'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain api(HttpSecurity http, SessionService sessions, Clock clock) {
        return http
                // Safe without a CSRF token: the app sends its token in a header. There is no
                // cookie that a browser would add by itself to a request of another site.
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .headers(headers -> headers
                        .contentSecurityPolicy(policy -> policy.policyDirectives(PAGE_POLICY))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER)))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        // The server's own forward to /error, after the request was judged.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/login", "/api/login/code",
                                "/api/login/google").permitAll()
                        // The pages of the form: files, the same for everyone.
                        .requestMatchers(HttpMethod.GET, "/form", "/answer", "/student-form/*")
                        .permitAll()
                        // Students have no account: the secret is in the link. Anything opened
                        // here needs a limit in RequestLimits.
                        .requestMatchers(HttpMethod.GET, "/api/form/*", "/api/answer").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/form/*",
                                "/api/answer/email-confirmation").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/answer").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                // Not beans: Spring Boot would also register them outside this chain. The
                // limits come first, before anything reads the database.
                .addFilterBefore(new RequestLimits(clock), AuthorizationFilter.class)
                .addFilterBefore(new BearerTokenFilter(sessions), AuthorizationFilter.class)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
