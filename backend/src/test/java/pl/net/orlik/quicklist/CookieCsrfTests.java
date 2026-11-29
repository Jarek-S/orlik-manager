package pl.net.orlik.quicklist;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.TestBrowser;

/**
 * Another site cannot act with a visitor's cookie (CSRF) even without a CSRF token: the browser refuses to send it
 * cross-site (SameSite=Lax, checked by the cookie tests), and if it did, CORS refuses foreign origins and GraphQL
 * accepts only JSON — the kinds of request a plain HTML form can send are rejected.
 */
@IntegrationTest
class CookieCsrfTests {

    private static final String MUTATION = """
            {"query":"mutation { claimQuickList(organizerToken: \\"x\\") { token } }"}""";
    private static final Cookie COOKIE = new Cookie(TestBrowser.COOKIE, "A".repeat(43));

    @Autowired
    MockMvcTester mvc;

    @Test
    void requestFromAnotherSiteIsRefused() {
        assertThat(mvc.post().uri("/graphql").header(HttpHeaders.ORIGIN, "https://evil.test").cookie(COOKIE)
                .contentType(MediaType.APPLICATION_JSON).content(MUTATION))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void formEncodedAndPlainTextBodiesAreRefused() {
        assertThat(mvc.post().uri("/graphql").cookie(COOKIE)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("query=mutation"))
                .hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(mvc.post().uri("/graphql").cookie(COOKIE)
                .contentType(MediaType.TEXT_PLAIN).content(MUTATION))
                .hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }
}
