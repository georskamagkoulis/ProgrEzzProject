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
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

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
 * above what one person needs. Each rule counts in a memory of its own: filling the memory of
 * one cannot block the others.
 *
 * <p>An IPv6 customer gets a network, and may get a site of many networks: a network counts
 * as one address, and its site has ten times the limit, or the same one for codes to sign in.
 * A site over its limit is refused before its network is counted, so it adds no more networks
 * to the memory. Many sites or many IPv4 addresses can still fill it, and then newcomers wait
 * (see {@link RequestCounter}): a limit in the reverse proxy in front of the application is
 * still needed.
 */
class RequestLimits extends OncePerRequestFilter {

    /** In bytes. The largest real request, 300 travel times, is about a third of it. */
    private static final int MAX_BODY = 64 * 1024;

    // An IPv6 customer gets a whole network of addresses, the same in the first 8 bytes.
    private static final int IPV6_NETWORK_BYTES = 8;
    // A customer may get a site of many networks, the same in the first 6 bytes.
    private static final int IPV6_SITE_BYTES = 6;
    // A site may be a school or a company, with many people behind it.
    private static final int SITE_FACTOR = 10;

    private static final List<Rule> RULES = List.of(
            // Each sends an email. A site gets no more than one address: several of its
            // networks together must stay below what a teacher may be sent (see LoginCodes),
            // or one stranger could use up the teacher's codes of the day.
            new Rule("code", matcher(HttpMethod.POST, "/api/login/code"), 10,
                    Duration.ofHours(24), 1),
            hourly("login", HttpMethod.POST, "/api/login", 30),
            // A proof with an unknown key may make the server ask Google for its keys again.
            hourly("google", HttpMethod.POST, "/api/login/google", 30),
            hourly("answer", HttpMethod.POST, "/api/form/*", 60),
            hourly("change", HttpMethod.PUT, "/api/answer", 60),
            hourly("change", HttpMethod.POST, "/api/answer/email-confirmation", 60),
            hourly("read", HttpMethod.GET, "/api/form/*", 300),
            hourly("read", HttpMethod.GET, "/api/answer", 300));

    private final Map<String, RequestCounter> countersByRule;

    RequestLimits(Clock clock) {
        this.countersByRule = RULES.stream()
                .map(Rule::name)
                .distinct()
                .collect(Collectors.toUnmodifiableMap(name -> name,
                        name -> new RequestCounter(clock)));
    }

    /**
     * At most {@code max} matching requests of one address in a period, and {@code siteFactor}
     * times as many of an IPv6 site.
     */
    private record Rule(String name, RequestMatcher matcher, int max, Duration period,
            int siteFactor) {
    }

    private static Rule hourly(String name, HttpMethod method, String path, int max) {
        return new Rule(name, matcher(method, path), max, Duration.ofHours(1), SITE_FACTOR);
    }

    /**
     * Who asks: an address, or the network of an IPv6 one with the site it belongs to.
     *
     * @param key the address, or the network in hex
     * @param site the site in hex, only for IPv6
     */
    private record Asker(String key, Optional<String> site) {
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
                .flatMap(rule -> waitFor(rule, asker(request.getRemoteAddr())));
    }

    private Optional<Duration> waitFor(Rule rule, Asker asker) {
        RequestCounter counter = countersByRule.get(rule.name());
        Optional<Duration> siteWait = asker.site().flatMap(site ->
                counter.count(site, rule.max() * rule.siteFactor(), rule.period()));
        return siteWait.isPresent()
                ? siteWait : counter.count(asker.key(), rule.max(), rule.period());
    }

    private static Asker asker(String address) {
        Asker asker = new Asker(address, Optional.empty());
        if (address.indexOf(':') >= 0) {
            try {
                // An address in digits is only parsed; nothing is looked up.
                InetAddress parsed = InetAddress.getByName(address);
                byte[] bytes = parsed.getAddress();
                asker = parsed instanceof Inet6Address
                        ? new Asker(prefix(bytes, IPV6_NETWORK_BYTES),
                                Optional.of(prefix(bytes, IPV6_SITE_BYTES)))
                        : new Asker(parsed.getHostAddress(), Optional.empty());
            } catch (UnknownHostException e) {
                // Not an address: counted as it is written.
                asker = new Asker(address, Optional.empty());
            }
        }
        return asker;
    }

    /** The first bytes in hex: a network and a site never have the same key. */
    private static String prefix(byte[] address, int bytes) {
        return HexFormat.of().formatHex(Arrays.copyOf(address, bytes));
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
