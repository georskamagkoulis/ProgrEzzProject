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

/**
 * Who may call what. Closed unless opened here: a new endpoint under {@code /api} needs a
 * signed-in teacher, and any other new path is refused, until a line below says otherwise.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, SessionService sessions, Clock clock) {
        return http
                // Safe without a CSRF token: the app sends its token in a header. There is no
                // cookie that a browser would add by itself to a request of another site.
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        // The server's own forward to /error, after the request was judged.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/login", "/api/login/code")
                        .permitAll()
                        // Students have no account: the secret is in the link. Anything opened
                        // here needs a limit in RequestLimits.
                        .requestMatchers(HttpMethod.GET, "/api/form/*", "/api/answer").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/form/*").permitAll()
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
