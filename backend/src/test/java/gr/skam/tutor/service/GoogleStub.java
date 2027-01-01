package gr.skam.tutor.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

/** Stands in for Google: publishes a key on this computer and signs proofs with it. */
public final class GoogleStub {

    /** The id of our app. */
    public static final String CLIENT_ID = "our-app.apps.googleusercontent.com";

    private static final int KEY_BITS = 2048;
    private static final String KEY_ID = "google-key";

    private final RSAKey key = newKey();
    // The same name as the real one, so that only the signature tells them apart.
    private final RSAKey forgedKey = newKey();
    private final AtomicInteger readings = new AtomicInteger();
    private final HttpServer server;

    /** Starts answering at {@link #keysUrl}, until the JVM ends. */
    public GoogleStub() {
        byte[] keys = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        try {
            server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/keys", exchange -> {
            readings.incrementAndGet();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, keys.length);
            try (exchange) {
                exchange.getResponseBody().write(keys);
            }
        });
        server.start();
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(KEY_BITS).keyID(KEY_ID).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Returns where the key is published.
     *
     * @return the address
     */
    public String keysUrl() {
        return "http://localhost:" + server.getAddress().getPort() + "/keys";
    }

    /**
     * Counts how often the key was read.
     *
     * @return how many times, since the start
     */
    public int timesRead() {
        return readings.get();
    }

    /**
     * Starts a valid proof for our app, of an account with an address that Google hosts.
     *
     * @param sub the account
     * @param email its address
     * @param now when it is made; it lasts an hour
     * @return the claims, to change before signing
     */
    public static JWTClaimsSet.Builder claims(String sub, String email, Instant now) {
        return new JWTClaimsSet.Builder()
                .issuer("https://accounts.google.com")
                .audience(CLIENT_ID)
                .subject(sub)
                .claim("email", email)
                .claim("email_verified", true)
                .claim("hd", "example.gr")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)));
    }

    /**
     * Signs a proof as Google does.
     *
     * @param claims what it says
     * @return the proof
     */
    public String sign(JWTClaimsSet.Builder claims) {
        return sign(claims, key, KEY_ID);
    }

    /**
     * Signs a proof with a key that is not Google's.
     *
     * @param claims what it says
     * @return the false proof
     */
    public String forge(JWTClaimsSet.Builder claims) {
        return forge(claims, KEY_ID);
    }

    /**
     * Signs a proof with a key that is not Google's.
     *
     * @param claims what it says
     * @param keyId the key it claims to be signed with
     * @return the false proof
     */
    public String forge(JWTClaimsSet.Builder claims, String keyId) {
        return sign(claims, forgedKey, keyId);
    }

    private static String sign(JWTClaimsSet.Builder claims, RSAKey with, String keyId) {
        try {
            SignedJWT proof = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(keyId).build(), claims.build());
            proof.sign(new RSASSASigner(with));
            return proof.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
