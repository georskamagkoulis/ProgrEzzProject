package gr.skam.tutor.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Makes the secrets of signing in and of the student form, and the hashes to store. */
@Component
class Secrets {

    private static final int CODES = 100_000_000;
    private static final int TOKEN_BYTES = 32;

    // Thread-safe, as a singleton's field must be.
    private final SecureRandom random = new SecureRandom();
    private final PasswordEncoder encoder;
    private final String unusableHash;

    Secrets(PasswordEncoder encoder) {
        this.encoder = encoder;
        this.unusableHash = encoder.encode(newToken());
    }

    /** Eight random digits, zeros in front included. */
    String newCode() {
        return String.format(Locale.ROOT, "%08d", random.nextInt(CODES));
    }

    /** 256 random bits, in characters that are safe in a header. */
    final String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** A slow, salted hash, for a code short enough to be guessed from a fast one. */
    String hashOfCode(String code) {
        return encoder.encode(code);
    }

    boolean matches(String code, String hash) {
        return encoder.matches(code, hash);
    }

    /** Takes as long as {@link #matches}, for when there is nothing to compare with. */
    void pretendToMatch(String code) {
        encoder.matches(code, unusableHash);
    }

    /** A fast hash, always the same for a token, so that a session can be found by it. */
    String hashOfToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform has SHA-256", e);
        }
    }
}
