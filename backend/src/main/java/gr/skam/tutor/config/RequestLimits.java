package gr.skam.tutor.config;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.web.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits what anyone can send without signing in: how often, per internet address, and how
 * large. The paths are matched exactly as {@link SecurityConfig} matches them, so no spelling
 * of a path is open there and unlimited here.
 *
 * <p>Many phones can share one address (mobile networks, a school), so the limits are far
 * above what one person needs.
 */
class RequestLimits extends OncePerRequestFilter {

    /** In bytes. The largest real request, 300 travel times, is about a third of it. */
    private static final int MAX_BODY = 64 * 1024;

    private static final Duration HOUR = Duration.ofHours(1);
    // An IPv6 customer gets a whole network of addresses, the same in the first 8 bytes.
    private static final int IPV6_NETWORK_BYTES = 8;

    private static final List<Rule> RULES = List.of(
            // Each code replaces the last and sends an email: see also LoginCodes.
            new Rule("code", matcher(HttpMethod.POST, "/api/login/code"), 10,
                    Duration.ofHours(24)),
            new Rule("login", matcher(HttpMethod.POST, "/api/login"), 30, HOUR),
            new Rule("answer", matcher(HttpMethod.POST, "/api/form/*"), 60, HOUR),
            new Rule("change", matcher(HttpMethod.PUT, "/api/answer"), 60, HOUR),
            new Rule("read", matcher(HttpMethod.GET, "/api/form/*"), 300, HOUR),
            new Rule("read", matcher(HttpMethod.GET, "/api/answer"), 300, HOUR));

    private final RequestCounter counter;

    RequestLimits(Clock clock) {
        this.counter = new RequestCounter(clock);
    }

    /** At most {@code max} matching requests of one address in a period. */
    private record Rule(String name, RequestMatcher matcher, int max, Duration period) {
    }

    private static RequestMatcher matcher(HttpMethod method, String path) {
        return PathPatternRequestMatcher.withDefaults().matcher(method, path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BODY) {
            refuse(response, HttpStatus.CONTENT_TOO_LARGE, ErrorCode.TOO_LARGE);
        } else if (request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null) {
            // A body sent in pieces does not say how large it is. No browser or app does it.
            refuse(response, HttpStatus.LENGTH_REQUIRED, ErrorCode.BAD_REQUEST);
        } else {
            Optional<Duration> wait = waitFor(request);
            if (wait.isPresent()) {
                // Rounded up, so that whoever waits exactly this long is let in.
                response.setHeader(HttpHeaders.RETRY_AFTER,
                        Long.toString(wait.get().toSeconds() + 1));
                refuse(response, HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS);
            } else {
                chain.doFilter(request, response);
            }
        }
    }

    private Optional<Duration> waitFor(HttpServletRequest request) {
        return RULES.stream()
                .filter(rule -> rule.matcher().matches(request))
                .findFirst()
                .flatMap(rule -> counter.count(
                        rule.name() + ' ' + network(request.getRemoteAddr()), rule.max(),
                        rule.period()));
    }

    /** The address, or for IPv6 the network it belongs to. */
    private static String network(String address) {
        if (address.indexOf(':') < 0) {
            return address;
        }
        try {
            // An address in digits is only parsed; nothing is looked up.
            InetAddress parsed = InetAddress.getByName(address);
            return parsed instanceof Inet6Address
                    ? HexFormat.of().formatHex(
                            Arrays.copyOf(parsed.getAddress(), IPV6_NETWORK_BYTES))
                    : parsed.getHostAddress();
        } catch (UnknownHostException e) {
            return address;
        }
    }

    /** The same form as the answers of {@code ApiErrors}, which sees only controllers. */
    private static void refuse(HttpServletResponse response, HttpStatus status, ErrorCode code)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getOutputStream().write("{\"status\":%d,\"code\":\"%s\"}"
                .formatted(status.value(), code).getBytes(StandardCharsets.UTF_8));
    }
}
