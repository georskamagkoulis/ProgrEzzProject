package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.JWTClaimsSet.Builder;
import com.nimbusds.jwt.PlainJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Which proofs of Google are believed, with real signatures and a key server of our own. */
class GoogleTokensTest {

    private static final Instant NOW = Instant.parse("2026-09-07T08:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("Europe/Athens"));
    private static final String SUB = "1234567890";
    private static final String EMAIL = "maria@example.gr";
    private static final GoogleStub GOOGLE = new GoogleStub();

    private final GoogleTokens tokens =
            new GoogleTokens(GOOGLE.keysUrl(), Set.of(GoogleStub.CLIENT_ID), CLOCK);

    /** What is read from a proof that is valid except for this change. */
    private Optional<GoogleAccount> readWith(UnaryOperator<Builder> change) {
        return tokens.read(GOOGLE.sign(change.apply(GoogleStub.claims(SUB, EMAIL, NOW))));
    }

    @Test
    void aProofOfGoogleForThisAppIsBelieved() {
        assertThat(readWith(claims -> claims))
                .contains(new GoogleAccount(SUB, Optional.of(EMAIL)));
        assertThat(readWith(claims -> claims.issuer("accounts.google.com"))).isPresent();
    }

    @Test
    void aProofSignedByAnyoneElseIsRefused() {
        Builder claims = GoogleStub.claims(SUB, EMAIL, NOW);

        assertThat(tokens.read(GOOGLE.forge(claims))).isEmpty();
        assertThat(tokens.read(new PlainJWT(claims.build()).serialize())).isEmpty();
        assertThat(tokens.read("not a proof")).isEmpty();
    }

    /** Another app could otherwise sign in here as any of its own users. */
    @Test
    void aProofMadeForAnotherAppIsRefused() {
        assertThat(readWith(claims -> claims.audience("another-app"))).isEmpty();
        assertThat(readWith(claims -> claims.audience((String) null))).isEmpty();
    }

    @Test
    void aProofOfAnotherIssuerIsRefused() {
        assertThat(readWith(claims -> claims.issuer("https://accounts.google.com.example.gr")))
                .isEmpty();
        assertThat(readWith(claims -> claims.issuer(null))).isEmpty();
    }

    /** With a minute more, for clocks that do not agree. */
    @Test
    void anExpiredProofIsRefused() {
        assertThat(tokens.read(GOOGLE.sign(
                GoogleStub.claims(SUB, EMAIL, NOW.minusSeconds(3661))))).isEmpty();
        assertThat(readWith(claims -> claims.expirationTime(null))).isEmpty();
    }

    @Test
    void aProofOfNobodyIsRefused() {
        assertThat(readWith(claims -> claims.subject(null))).isEmpty();
    }

    @Test
    void aGmailAddressBelongsToItsAccount() {
        assertThat(readWith(claims -> claims.claim("hd", null).claim("email", "Maria@Gmail.com")))
                .contains(new GoogleAccount(SUB, Optional.of("Maria@Gmail.com")));
    }

    /** A Google account can be made with any address, whose owner may have changed since. */
    @ParameterizedTest
    @ValueSource(strings = {"maria@yahoo.gr", "maria@gmail.com.example.gr"})
    void googleDoesNotAnswerForTheAddressOfAnotherProvider(String email) {
        assertThat(readWith(claims -> claims.claim("hd", null).claim("email", email)))
                .contains(new GoogleAccount(SUB, Optional.empty()));
    }

    @Test
    void anAddressThatWasNotVerifiedIsNotUsed() {
        GoogleAccount withoutEmail = new GoogleAccount(SUB, Optional.empty());

        assertThat(List.of(
                readWith(claims -> claims.claim("email_verified", false)),
                readWith(claims -> claims.claim("email_verified", false)
                        .claim("hd", null).claim("email", "maria@gmail.com")),
                readWith(claims -> claims.claim("email_verified", null)),
                readWith(claims -> claims.claim("email", null))))
                .containsOnly(Optional.of(withoutEmail));
    }

    @Test
    void withoutAnIdOfOurAppEveryProofIsRefused() {
        GoogleTokens notSetUp = new GoogleTokens(GOOGLE.keysUrl(), Set.of(), CLOCK);

        assertThat(notSetUp.read(GOOGLE.sign(GoogleStub.claims(SUB, EMAIL, NOW)))).isEmpty();
    }

    /** False proofs must not make this server flood Google, or keep true ones out. */
    @Test
    void proofsWithUnknownKeysDoNotReadTheKeysEachTime() {
        GoogleStub google = new GoogleStub();
        GoogleTokens reader =
                new GoogleTokens(google.keysUrl(), Set.of(GoogleStub.CLIENT_ID), CLOCK);
        Builder claims = GoogleStub.claims(SUB, EMAIL, NOW);

        for (int i = 0; i < 20; i++) {
            assertThat(reader.read(google.forge(claims, "unknown-" + i))).isEmpty();
        }

        assertThat(reader.read(google.sign(claims))).isPresent();
        assertThat(google.timesRead()).isBetween(1, 3);
    }

    @Test
    void whenTheKeysCannotBeReadNothingIsBelieved() {
        GoogleTokens offline = new GoogleTokens(GOOGLE.keysUrl().replace("keys", "missing"),
                Set.of(GoogleStub.CLIENT_ID), CLOCK);

        assertThat(offline.read(GOOGLE.sign(GoogleStub.claims(SUB, EMAIL, NOW)))).isEmpty();
    }

    @Test
    void theAccountNeverShowsInALog() {
        JWTClaimsSet claims = GoogleStub.claims(SUB, EMAIL, NOW).build();

        assertThat(new GoogleAccount(claims.getSubject(), Optional.of(EMAIL)).toString())
                .doesNotContain(SUB).doesNotContain(EMAIL);
    }
}
