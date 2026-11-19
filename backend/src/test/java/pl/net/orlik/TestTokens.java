package pl.net.orlik;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Access tokens for tests, shaped like Keycloak's. Signed with a key generated for the test run and published
 * by {@link TestIssuer}; defaults: valid for 5 minutes, issuer and audience accepted by the backend.
 */
public final class TestTokens {

    public static final String AUDIENCE = "orlik-api";
    /** The client the token was issued to (claim {@code azp}), as for the web application. */
    public static final String CLIENT = "orlik-web";

    private static final String KEY_ID = "test-key";
    private static final RSAKey SIGNING_KEY = rsaKey(KEY_ID);

    private TestTokens() {
    }

    /** A valid token of the user {@code sub} with a verified e-mail. */
    public static String token(String sub, String email) {
        return token(sub, email, claims -> {
        });
    }

    /** A token of {@code sub} with defaults changed by {@code customizer} (e.g. another issuer, expiry). */
    public static String token(String sub, String email, Consumer<JwtClaimsSet.Builder> customizer) {
        return encode(SIGNING_KEY, sub, email, customizer);
    }

    /** A token otherwise valid, but signed with another key under the same key id. */
    public static String tokenSignedWithUnknownKey(String sub, String email) {
        return encode(rsaKey(KEY_ID), sub, email, claims -> {
        });
    }

    /** The public half of the signing key, as served on the issuer's JWKS endpoint. */
    static JWKSet publicKeys() {
        return new JWKSet(SIGNING_KEY.toPublicJWK());
    }

    private static String encode(RSAKey key, String sub, String email, Consumer<JwtClaimsSet.Builder> customizer) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(TestIssuer.issuerUri())
                .audience(List.of(AUDIENCE))
                .subject(sub)
                .claim("azp", CLIENT)
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(5)))
                .claim("auth_time", now.getEpochSecond())
                .claim("email", email)
                .claim("email_verified", true);
        customizer.accept(claims);
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<SecurityContext>(new JWKSet(key)));
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(key.getKeyID()).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private static RSAKey rsaKey(String keyId) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyID(keyId)
                    .algorithm(JWSAlgorithm.RS256)
                    .build();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
