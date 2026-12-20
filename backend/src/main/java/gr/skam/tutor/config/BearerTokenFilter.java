package gr.skam.tutor.config;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.service.SessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Recognizes the teacher from {@code Authorization: Bearer <token>}. A missing or unknown
 * token is no error here: the request goes on as anonymous, and the rules of
 * {@link SecurityConfig} refuse it where a teacher is needed.
 */
class BearerTokenFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final SessionService sessions;

    BearerTokenFilter(SessionService sessions) {
        this.sessions = sessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        Optional.ofNullable(request.getHeader(HttpHeaders.AUTHORIZATION))
                .filter(header -> header.startsWith(PREFIX))
                .map(header -> header.substring(PREFIX.length()))
                .flatMap(sessions::find)
                .ifPresent(BearerTokenFilter::signIn);
        // Spring Security clears the context when the request ends.
        chain.doFilter(request, response);
    }

    private static void signIn(SignedInTeacher teacher) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                new PreAuthenticatedAuthenticationToken(teacher, null, List.of()));
        SecurityContextHolder.setContext(context);
    }
}
