package gr.skam.tutor.service;

import java.net.MalformedURLException;
import java.net.URI;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.jwk.source.RateLimitReachedException;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Checks the proofs that Google gives the app when a teacher signs in there: signed with one of
 * Google's keys, made for this app, and not expired. The keys are read from Google when first
 * needed, and kept for a while.
 */
@Component
final class GoogleTokens {

    private static final Logger LOG = LoggerFactory.getLogger(GoogleTokens.class);

    /** Google writes its name both ways. */
    private static final Set<String> ISSUERS =
            Set.of("accounts.google.com", "https://accounts.google.com");
    private static final int MAX_WAIT_MILLIS = 5000;

    private final JwtDecoder decoder;

    /**
     * Prepares the checks; nothing is read from Google yet.
     *
     * @param keysUrl where Google publishes the keys it signs with
     * @param clientIds the ids of this app at Google; with none, every proof is refused
     * @param clock tells whether a proof has expired
     */
    GoogleTokens(@Value("${tutor.google.keys-url}") String keysUrl,
            @Value("${tutor.google.client-ids}") Set<String> clientIds, Clock clock) {
        NimbusJwtDecoder checks = NimbusJwtDecoder.withJwkSource(keysAt(keysUrl))
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        JwtTimestampValidator notExpired = new JwtTimestampValidator();
        notExpired.setClock(clock);
        checks.setJwtValidator(new DelegatingOAuth2TokenValidator<>(List.of(
                notExpired,
                // The validator above lets a proof without an end through.
                new JwtClaimValidator<>(JwtClaimNames.EXP, end -> end != null),
                new JwtClaimValidator<>(JwtClaimNames.ISS,
                        issuer -> issuer != null && ISSUERS.contains(issuer.toString())),
                // Otherwise another app could send the proofs that its own users gave it.
                new JwtClaimValidator<Collection<String>>(JwtClaimNames.AUD,
                        apps -> apps != null && apps.stream().anyMatch(clientIds::contains)))));
        this.decoder = checks;
    }

    /**
     * Keeps the keys for some minutes, and reads them again for a proof with an unknown one, but
     * not for every such proof: false ones must not make this server flood Google.
     */
    private static JWKSource<SecurityContext> keysAt(String url) {
        try {
            return JWKSourceBuilder.<SecurityContext>create(URI.create(url).toURL(),
                    new DefaultResourceRetriever(MAX_WAIT_MILLIS, MAX_WAIT_MILLIS,
                            JWKSourceBuilder.DEFAULT_HTTP_SIZE_LIMIT)).build();
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("Not an address: tutor.google.keys-url", e);
        }
    }

    /**
     * Reads a proof.
     *
     * @param idToken the proof as the app sent it
     * @return the account it is about; empty if it is not valid, or if Google's keys could not
     *         be read to check it
     */
    Optional<GoogleAccount> read(String idToken) {
        try {
            Jwt proof = decoder.decode(idToken);
            return Optional.ofNullable(proof.getSubject())
                    .map(sub -> new GoogleAccount(sub, ownEmail(proof)));
        } catch (BadJwtException e) {
            LOG.debug("A Google proof was refused");
            return Optional.empty();
        } catch (JwtException e) {
            // Signing in with a code still works. Without messages, which may hold the proof.
            if (e.getCause() instanceof RateLimitReachedException) {
                LOG.info("Google proofs with unknown keys: many at once, so probably false");
            } else {
                LOG.warn("Google's keys could not be read: {}",
                        Objects.requireNonNullElse(e.getCause(), e).getClass().getSimpleName());
            }
            return Optional.empty();
        }
    }

    /**
     * Google answers only for Gmail addresses and for those of an organisation it hosts (claim
     * {@code hd}). For any other it once sent an email there, and the owner may have changed.
     */
    private static Optional<String> ownEmail(Jwt proof) {
        boolean verified = Boolean.TRUE.equals(proof.getClaimAsBoolean("email_verified"));
        boolean hosted = proof.hasClaim("hd");
        return Optional.ofNullable(proof.getClaimAsString("email"))
                .filter(email -> verified && (hosted
                        || email.toLowerCase(Locale.ROOT).endsWith("@gmail.com")));
    }
}
