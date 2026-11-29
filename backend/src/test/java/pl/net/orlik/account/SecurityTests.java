package pl.net.orlik.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestTokens;

/** HTTP security: which requests pass without a token and which tokens are rejected. */
@IntegrationTest
class SecurityTests {

    /** An unknown path: 404 means the request got past authentication, 401 that it did not. */
    private static final String PROTECTED_PATH = "/no-such-endpoint";

    @Autowired
    MockMvcTester mvc;

    @Test
    void healthIsPublicAndShowsNoDetails() {
        var health = assertThat(mvc.get().uri("/actuator/health")).hasStatusOk().bodyJson();
        health.extractingPath("$.status").isEqualTo("UP");
        health.doesNotHavePath("$.components");
        health.doesNotHavePath("$.details");
    }

    @Test
    void otherActuatorEndpointsAreClosed() {
        assertThat(mvc.get().uri("/actuator/env")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/actuator/env").header(HttpHeaders.AUTHORIZATION, bearer(validToken())))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void requestWithoutTokenIsRejected() {
        assertThat(mvc.get().uri(PROTECTED_PATH)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void graphQlIsOpenWithoutTokenButNotWithAnInvalidOne() {
        String query = """
                {"query":"{ __typename }"}""";
        assertThat(mvc.post().uri("/graphql").contentType(MediaType.APPLICATION_JSON).content(query))
                .hasStatusOk();
        assertThat(mvc.post().uri("/graphql").contentType(MediaType.APPLICATION_JSON).content(query)
                .header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.tokenSignedWithUnknownKey("u", "u@example.com"))))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/graphql")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void validTokenIsAccepted() {
        assertThat(mvc.get().uri(PROTECTED_PATH).header(HttpHeaders.AUTHORIZATION, bearer(validToken())))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        String token = TestTokens.token("security-user", "security@example.com",
                claims -> claims.issuer("http://localhost:1/realms/orlik"));
        assertThat(mvc.get().uri(PROTECTED_PATH).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void tokenForAnotherAudienceIsRejected() {
        String token = TestTokens.token("security-user", "security@example.com",
                claims -> claims.audience(java.util.List.of("account")));
        assertThat(mvc.get().uri(PROTECTED_PATH).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void tokenIssuedToAnotherClientIsRejected() {
        String token = TestTokens.token("security-user", "security@example.com",
                claims -> claims.claim("azp", "other-client"));
        assertThat(mvc.get().uri(PROTECTED_PATH).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void tokenWithoutClientIsRejected() {
        String token = TestTokens.token("security-user", "security@example.com",
                claims -> claims.claims(all -> all.remove("azp")));
        assertThat(mvc.get().uri(PROTECTED_PATH).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void expiredTokenIsRejected() {
        Instant hourAgo = Instant.now().minusSeconds(3600);
        String token = TestTokens.token("security-user", "security@example.com",
                claims -> claims.issuedAt(hourAgo).expiresAt(hourAgo.plusSeconds(300)));
        assertThat(mvc.get().uri(PROTECTED_PATH).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void tokenSignedWithUnknownKeyIsRejected() {
        String token = TestTokens.tokenSignedWithUnknownKey("security-user", "security@example.com");
        assertThat(mvc.get().uri(PROTECTED_PATH).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private static String validToken() {
        return TestTokens.token("security-user", "security@example.com");
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
